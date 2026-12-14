// =============================================================================
// Monogram AI Studio — Zero-Secret Supabase Edge Function Proxy
// =============================================================================
// Keeps NVIDIA_API_KEY 100% hidden on the server so it never ships inside the
// Android APK or reaches end users.
//
// Deployment (run once from project root with Supabase CLI):
//   supabase secrets set NVIDIA_API_KEY=nvapi-your-real-key-here
//   supabase functions deploy monogram-ai-studio --no-verify-jwt
// =============================================================================

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

const FLUX_KLEIN_ENDPOINT =
  "https://ai.api.nvidia.com/v1/genai/black-forest-labs/flux-3-image-klein";
const NVIDIA_CHAT_ENDPOINT =
  "https://integrate.api.nvidia.com/v1/chat/completions";

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const ASPECT_DIMENSIONS: Record<string, { width: number; height: number }> = {
  "1:1": { width: 1024, height: 1024 },
  "4:5": { width: 896, height: 1152 },
  "16:9": { width: 1280, height: 768 },
  "9:16": { width: 768, height: 1280 },
};

const MAX_PROMPT_LENGTH = 800;
const MAX_IMAGE_DATA_URI_LENGTH = 7_500_000;

interface ProxyRequestBody {
  action?: string;
  session_token?: string;
  prompt?: string;
  aspect_ratio?: string;
  steps?: number;
  seed?: number;
  image_data_uri?: string;
  query?: string;
}

function jsonResponse(
  payload: Record<string, unknown>,
  status = 200,
): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/json",
    },
  });
}

async function sha256Hex(input: string): Promise<string> {
  const bytes = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

async function verifyMonogramSession(
  sessionToken: string,
): Promise<{ ok: true; userId: string } | { ok: false; status: number; message: string }> {
  const cleanToken = sessionToken.trim();
  if (cleanToken.length < 16 || cleanToken.length > 256) {
    return {
      ok: false,
      status: 401,
      message: "Sign in to Monogram before using AI Studio.",
    };
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL")?.replace(/\/+$/, "");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceRoleKey) {
    return {
      ok: false,
      status: 500,
      message: "Server session verification is unavailable.",
    };
  }

  const tokenHash = await sha256Hex(cleanToken);
  const queryUrl =
    `${supabaseUrl}/rest/v1/user_sessions?token_hash=eq.${encodeURIComponent(tokenHash)}&select=user_id,users(id,is_suspended)&limit=1`;

  const resp = await fetch(queryUrl, {
    method: "GET",
    headers: {
      apikey: serviceRoleKey,
      Authorization: `Bearer ${serviceRoleKey}`,
      Accept: "application/json",
    },
  });

  if (!resp.ok) {
    return {
      ok: false,
      status: 502,
      message: "Could not verify your Monogram session right now.",
    };
  }

  const rows = await resp.json();
  if (!Array.isArray(rows) || rows.length === 0) {
    return {
      ok: false,
      status: 401,
      message: "Your Monogram session has expired. Please sign in again.",
    };
  }

  const sessionRow = rows[0] as {
    user_id?: string;
    users?: { id?: string; is_suspended?: boolean } | null;
  };
  if (sessionRow.users?.is_suspended === true) {
    return {
      ok: false,
      status: 403,
      message: "This account is suspended and cannot invoke AI Studio.",
    };
  }

  const userId = sessionRow.user_id ?? sessionRow.users?.id;
  if (!userId) {
    return {
      ok: false,
      status: 401,
      message: "Invalid Monogram session.",
    };
  }

  return { ok: true, userId };
}

function resolveDimensions(aspectRatio?: string): { width: number; height: number } {
  if (aspectRatio && ASPECT_DIMENSIONS[aspectRatio]) {
    return ASPECT_DIMENSIONS[aspectRatio];
  }
  return ASPECT_DIMENSIONS["1:1"];
}

function extractImageBase64(data: Record<string, unknown>): {
  base64: string | null;
  seed: number;
} {
  const artifacts = data.artifacts;
  if (Array.isArray(artifacts) && artifacts.length > 0) {
    const first = artifacts[0] as Record<string, unknown>;
    const b64 = typeof first.base64 === "string" ? first.base64 : null;
    const seed = typeof first.seed === "number" ? first.seed : 0;
    if (b64 && b64.length > 64) {
      return { base64: b64, seed };
    }
  }
  if (typeof data.image === "string" && data.image.length > 64) {
    return { base64: data.image, seed: typeof data.seed === "number" ? data.seed : 0 };
  }
  if (Array.isArray(data.data) && data.data.length > 0) {
    const first = data.data[0] as Record<string, unknown>;
    if (typeof first.b64_json === "string" && first.b64_json.length > 64) {
      return { base64: first.b64_json, seed: 0 };
    }
  }
  return { base64: null, seed: 0 };
}

async function handleFluxRequest(
  mode: "Image Generation" | "Image Editing",
  body: ProxyRequestBody,
  nvidiaApiKey: string,
): Promise<Response> {
  const cleanPrompt = (body.prompt ?? "").trim();
  if (cleanPrompt.length < 2) {
    return jsonResponse(
      { error_code: "INVALID_PROMPT", message: "Describe what you want FLUX to create or edit." },
      400,
    );
  }
  if (cleanPrompt.length > MAX_PROMPT_LENGTH) {
    return jsonResponse(
      {
        error_code: "PROMPT_TOO_LONG",
        message: `Prompt must be ${MAX_PROMPT_LENGTH} characters or fewer.`,
      },
      400,
    );
  }

  let imageDataUri: string | undefined;
  if (mode === "Image Editing") {
    const rawImg = (body.image_data_uri ?? "").trim();
    if (!rawImg.startsWith("data:image/") || !rawImg.includes(";base64,")) {
      return jsonResponse(
        { error_code: "INVALID_IMAGE", message: "A valid photo is required for AI editing." },
        400,
      );
    }
    if (rawImg.length > MAX_IMAGE_DATA_URI_LENGTH) {
      return jsonResponse(
        { error_code: "IMAGE_TOO_LARGE", message: "Source photo is too large for AI editing." },
        413,
      );
    }
    imageDataUri = rawImg;
  }

  const { width, height } = resolveDimensions(body.aspect_ratio);
  const requestedSteps = Math.round(Number(body.steps ?? 0));
  const seed = Math.max(0, Math.min(2_147_483_647, Math.round(Number(body.seed ?? 0))));

  const steps4 = requestedSteps > 0 ? Math.max(4, Math.min(50, requestedSteps)) : 4;
  const steps16 = requestedSteps > 0 ? Math.max(4, Math.min(50, requestedSteps)) : 16;

  const candidatePayloads: Array<Record<string, unknown>> =
    mode === "Image Generation"
      ? [
          {
            prompt: cleanPrompt,
            mode: "Image Generation",
            width,
            height,
            cfg_scale: 1,
            steps: steps4,
            seed,
            samples: 1,
          },
          {
            prompt: cleanPrompt,
            mode: "base",
            width,
            height,
            cfg_scale: 3.5,
            steps: steps16,
            seed,
            samples: 1,
          },
          {
            prompt: cleanPrompt,
            width,
            height,
            cfg_scale: 3.5,
            steps: steps16,
            seed,
            samples: 1,
          },
          {
            prompt: cleanPrompt,
            width,
            height,
            cfg_scale: 1,
            steps: steps4,
          },
          {
            prompt: cleanPrompt,
            aspect_ratio: body.aspect_ratio || "1:1",
            cfg_scale: 1,
            steps: steps4,
          },
          {
            prompt: cleanPrompt,
          },
        ]
      : [
          {
            prompt: cleanPrompt,
            mode: "Image Editing",
            image: imageDataUri,
            width,
            height,
            cfg_scale: 1,
            steps: steps4,
            seed,
            samples: 1,
          },
          {
            prompt: cleanPrompt,
            mode: "Image Editing",
            images: [imageDataUri],
            width,
            height,
            cfg_scale: 1,
            steps: steps4,
            seed,
            samples: 1,
          },
          {
            prompt: cleanPrompt,
            mode: "Image Editing",
            image: imageDataUri,
            cfg_scale: 3.5,
            steps: steps16,
            seed,
            samples: 1,
          },
          {
            prompt: cleanPrompt,
            mode: "Image Editing",
            images: [imageDataUri],
            cfg_scale: 3.5,
            steps: steps16,
            seed,
            samples: 1,
          },
          {
            prompt: cleanPrompt,
            image: imageDataUri,
            width,
            height,
            cfg_scale: 3.5,
            steps: steps16,
            seed,
          },
          {
            prompt: cleanPrompt,
            images: [imageDataUri],
            width,
            height,
            cfg_scale: 3.5,
            steps: steps16,
            seed,
          },
          {
            prompt: cleanPrompt,
            image: imageDataUri,
            cfg_scale: 1,
            steps: steps4,
          },
          {
            prompt: cleanPrompt,
            images: [imageDataUri],
            cfg_scale: 1,
            steps: steps4,
          },
        ];

  let upstream: Response | null = null;
  const collectedErrors: string[] = [];

  for (let i = 0; i < candidatePayloads.length; i++) {
    const attempt = await fetch(FLUX_KLEIN_ENDPOINT, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${nvidiaApiKey}`,
        Accept: "application/json",
        "Content-Type": "application/json",
      },
      body: JSON.stringify(candidatePayloads[i]),
    });

    if (attempt.ok) {
      upstream = attempt;
      break;
    }

    const errBody = await attempt.text().catch(() => "");
    if (errBody.trim()) {
      collectedErrors.push(errBody.trim());
    }
    if (attempt.status !== 400 && attempt.status !== 422) {
      upstream = attempt;
      break;
    }
    upstream = attempt;
  }

  if (!upstream) {
    return jsonResponse(
      {
        error_code: "UPSTREAM_ERROR",
        message: "FLUX AI Studio could not reach NVIDIA NIM.",
      },
      502,
    );
  }

  if (!upstream.ok) {
    const status = upstream.status;
    if (status === 401 || status === 403) {
      return jsonResponse(
        {
          error_code: "UPSTREAM_AUTH",
          message: "Server AI credentials were rejected by NVIDIA NIM. Check NVIDIA_API_KEY in Supabase Secrets.",
        },
        502,
      );
    }
    if (status === 429) {
      return jsonResponse(
        {
          error_code: "RATE_LIMITED",
          message: "AI Studio is busy right now. Please wait a moment and try again.",
        },
        429,
      );
    }
    if (status === 422 || status === 400) {
      const parsedMessages = Array.from(
        new Set(
          collectedErrors.map((rawErr) => {
            try {
              const errJson = JSON.parse(rawErr) as Record<string, unknown>;
              if (typeof errJson.detail === "string" && errJson.detail.trim()) {
                return errJson.detail.trim();
              }
              if (Array.isArray(errJson.detail) && errJson.detail.length > 0) {
                const first = errJson.detail[0] as Record<string, unknown>;
                const loc = Array.isArray(first.loc) ? first.loc.join(".") : "field";
                const msg = typeof first.msg === "string" ? first.msg : "invalid value";
                return `NVIDIA NIM validation (${loc}): ${msg}`;
              }
              if (typeof errJson.title === "string" && errJson.title.trim()) {
                return errJson.title.trim();
              }
            } catch {
              // fallback below
            }
            return rawErr.slice(0, 140);
          }),
        ),
      );
      const detailMsg = (
        parsedMessages.length > 0
          ? parsedMessages.slice(0, 2).join(" | ")
          : "FLUX could not process that request."
      ).slice(0, 260);
      return jsonResponse(
        {
          error_code: "INVALID_GENERATION_REQUEST",
          message: detailMsg,
        },
        400,
      );
    }
    return jsonResponse(
      {
        error_code: "UPSTREAM_ERROR",
        message: "FLUX AI Studio is temporarily unavailable. Please try again shortly.",
      },
      502,
    );
  }

  const data = (await upstream.json()) as Record<string, unknown>;
  const { base64, seed: returnedSeed } = extractImageBase64(data);
  if (!base64) {
    return jsonResponse(
      {
        error_code: "EMPTY_ARTIFACT",
        message: "FLUX returned no image output. Try adjusting your prompt.",
      },
      502,
    );
  }

  return jsonResponse({
    image_base64: base64,
    seed: returnedSeed,
    width,
    height,
    model: "black-forest-labs/flux-3-image-klein",
  });
}

function localSemanticExpansion(rawQuery: string): {
  expanded_terms: string[];
  suggested_vibes: string[];
  summary: string;
} {
  const q = rawQuery.toLowerCase().trim();
  const terms = new Set<string>(
    q.split(/[^a-z0-9]+/).filter((t) => t.length >= 2),
  );
  const vibes = new Set<string>();

  const lexicon: Array<{ triggers: string[]; add: string[]; vibe: string }> = [
    {
      triggers: ["moody", "dark", "noir", "night", "shadow", "midnight", "rain"],
      add: ["night", "shadow", "rain", "street", "dark", "noir", "neon", "cinematic"],
      vibe: "Moody Noir",
    },
    {
      triggers: ["neon", "cyber", "glass", "futuristic", "glow", "city", "tokyo"],
      add: ["neon", "cyber", "city", "lights", "glass", "night", "urban", "reflection"],
      vibe: "Cyber Glass",
    },
    {
      triggers: ["minimal", "architecture", "clean", "modern", "building", "concrete", "mono"],
      add: ["minimal", "architecture", "geometry", "concrete", "lines", "monochrome", "studio"],
      vibe: "Minimal Architecture",
    },
    {
      triggers: ["golden", "sunset", "warm", "portrait", "analog", "film", "sun", "glow"],
      add: ["golden", "sunset", "warm", "portrait", "film", "35mm", "light", "candid"],
      vibe: "Golden Portraits",
    },
    {
      triggers: ["nature", "ocean", "sea", "mountain", "forest", "travel", "sky", "cloud"],
      add: ["nature", "landscape", "ocean", "mountain", "sky", "travel", "outdoor", "horizon"],
      vibe: "Wild Horizons",
    },
    {
      triggers: ["reel", "motion", "video", "clip", "action", "dynamic", "dance"],
      add: ["video", "motion", "cinematic", "clip", "dynamic", "reel"],
      vibe: "Motion Reels",
    },
  ];

  for (const entry of lexicon) {
    if (entry.triggers.some((trig) => q.includes(trig))) {
      entry.add.forEach((word) => terms.add(word));
      vibes.add(entry.vibe);
    }
  }

  if (vibes.size === 0) {
    vibes.add("Editorial Curated");
  }

  return {
    expanded_terms: Array.from(terms).slice(0, 14),
    suggested_vibes: Array.from(vibes).slice(0, 4),
    summary: `Semantic visual match for "${rawQuery.trim()}"`,
  };
}

async function handleExploreAssist(
  body: ProxyRequestBody,
  nvidiaApiKey: string,
): Promise<Response> {
  const cleanQuery = (body.query ?? body.prompt ?? "").trim();
  if (cleanQuery.length < 2) {
    return jsonResponse(
      { error_code: "INVALID_QUERY", message: "Enter a mood, scene, or photography style to explore." },
      400,
    );
  }

  const fallback = localSemanticExpansion(cleanQuery);

  try {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 7000);
    const resp = await fetch(NVIDIA_CHAT_ENDPOINT, {
      method: "POST",
      signal: controller.signal,
      headers: {
        Authorization: `Bearer ${nvidiaApiKey}`,
        Accept: "application/json",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: "meta/llama-3.1-8b-instruct",
        temperature: 0.2,
        max_tokens: 180,
        messages: [
          {
            role: "system",
            content:
              "You expand social photography search queries into concise search keywords. Return ONLY valid JSON with keys: expanded_terms (array of 6-12 lowercase single words), suggested_vibes (array of 2-3 short 2-word mood labels), summary (short sentence under 70 chars).",
          },
          {
            role: "user",
            content: `Query: ${cleanQuery.slice(0, 160)}`,
          },
        ],
      }),
    });
    clearTimeout(timeoutId);

    if (resp.ok) {
      const json = (await resp.json()) as {
        choices?: Array<{ message?: { content?: string } }>;
      };
      const rawText = json.choices?.[0]?.message?.content ?? "";
      const start = rawText.indexOf("{");
      const end = rawText.lastIndexOf("}");
      if (start >= 0 && end > start) {
        const parsed = JSON.parse(rawText.slice(start, end + 1)) as {
          expanded_terms?: unknown;
          suggested_vibes?: unknown;
          summary?: unknown;
        };
        const aiTerms = Array.isArray(parsed.expanded_terms)
          ? parsed.expanded_terms
              .map((t) => String(t).toLowerCase().trim())
              .filter((t) => t.length >= 2 && t.length <= 24)
          : [];
        const aiVibes = Array.isArray(parsed.suggested_vibes)
          ? parsed.suggested_vibes
              .map((v) => String(v).trim())
              .filter((v) => v.length >= 2 && v.length <= 28)
          : [];
        const mergedTerms = Array.from(new Set([...aiTerms, ...fallback.expanded_terms])).slice(0, 14);
        const mergedVibes = (aiVibes.length > 0 ? aiVibes : fallback.suggested_vibes).slice(0, 4);
        const summary =
          typeof parsed.summary === "string" && parsed.summary.trim().length > 4
            ? parsed.summary.trim().slice(0, 90)
            : fallback.summary;
        return jsonResponse({
          expanded_terms: mergedTerms,
          suggested_vibes: mergedVibes,
          summary,
          source: "nvidia_proxy",
        });
      }
    }
  } catch {
    // Gracefully fall back to curated photography semantic expansion
  }

  return jsonResponse({
    ...fallback,
    source: "semantic_fallback",
  });
}

serve(async (req: Request): Promise<Response> => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: CORS_HEADERS });
  }

  if (req.method !== "POST") {
    return jsonResponse(
      { error_code: "METHOD_NOT_ALLOWED", message: "Use POST for Monogram AI Studio." },
      405,
    );
  }

  let body: ProxyRequestBody;
  try {
    body = (await req.json()) as ProxyRequestBody;
  } catch {
    return jsonResponse(
      { error_code: "INVALID_JSON", message: "Invalid JSON payload." },
      400,
    );
  }

  const sessionCheck = await verifyMonogramSession(body.session_token ?? "");
  if (!sessionCheck.ok) {
    return jsonResponse(
      { error_code: "UNAUTHORIZED", message: sessionCheck.message },
      sessionCheck.status,
    );
  }

  const nvidiaApiKey = Deno.env.get("NVIDIA_API_KEY")?.trim();
  if (!nvidiaApiKey) {
    return jsonResponse(
      {
        error_code: "AI_NOT_CONFIGURED",
        message:
          "Server AI key is not set yet. Configure NVIDIA_API_KEY in your Supabase Edge Function secrets.",
      },
      503,
    );
  }

  const action = (body.action ?? "").trim().toLowerCase();
  switch (action) {
    case "generate":
      return await handleFluxRequest("Image Generation", body, nvidiaApiKey);
    case "edit":
      return await handleFluxRequest("Image Editing", body, nvidiaApiKey);
    case "explore_assist":
      return await handleExploreAssist(body, nvidiaApiKey);
    default:
      return jsonResponse(
        {
          error_code: "UNSUPPORTED_ACTION",
          message: "Supported actions are generate, edit, and explore_assist.",
        },
        400,
      );
  }
});
