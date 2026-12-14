package com.example.domain

enum class PasskeyType(val label: String) {
    NONE("Off"),
    BIOMETRIC_DEVICE("Face ID / Device Lock"),
    PATTERN("Pattern"),
    PIN("PIN"),
    PASSWORD("Password"),
    ;

    companion object {
        fun fromWire(raw: String?): PasskeyType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

data class PasskeyConfig(
    val type: PasskeyType = PasskeyType.NONE,
    val digestHash: String = "",
    val lockOnOpen: Boolean = true,
    val boundUserId: String = "",
    val decoyType: PasskeyType = PasskeyType.NONE,
    val decoyDigestHash: String = "",
    val decoyTargetUserId: String = "",
) {
    val isEnabled: Boolean
        get() = type != PasskeyType.NONE &&
            (type == PasskeyType.BIOMETRIC_DEVICE || digestHash.isNotBlank())

    val hasDecoy: Boolean
        get() = decoyType != PasskeyType.NONE && decoyDigestHash.isNotBlank()
}
