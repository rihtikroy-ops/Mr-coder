package com.example.llama

enum class Role(val label: String) {
    CODER("Coder"),
    PLANNER("Planner"),
}

data class ModelEntry(
    val id: String,
    val displayName: String,
    val quant: String,
    val sizeBytes: Long,
    val role: Role,
    val downloadUrl: String,
    val sha256: String? = null,
    val needsFlagshipRam: Boolean = false,
    val notes: String = "",
)

object ModelCatalog {
    val entries: List<ModelEntry> = listOf(
        ModelEntry(
            id = "qwen2.5-coder-3b-q4km",
            displayName = "Qwen2.5-Coder 3B Instruct",
            quant = "Q4_K_M",
            sizeBytes = 2_050_000_000L,
            role = Role.CODER,
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-Coder-3B-Instruct-GGUF/resolve/main/qwen2.5-coder-3b-instruct-q4_k_m.gguf",
            notes = "Default on-device coder model for 6-8 GB phones",
        ),
        ModelEntry(
            id = "qwen2.5-coder-3b-q40",
            displayName = "Qwen2.5-Coder 3B Instruct",
            quant = "Q4_0 (KleidiAI)",
            sizeBytes = 1_920_000_000L,
            role = Role.CODER,
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-Coder-3B-Instruct-GGUF/resolve/main/qwen2.5-coder-3b-instruct-q4_0.gguf",
            notes = "ARM KleidiAI optimized quantization",
        ),
        ModelEntry(
            id = "deepseek-r1-distill-qwen-1.5b-q4km",
            displayName = "DeepSeek-R1-Distill 1.5B",
            quant = "Q4_K_M",
            sizeBytes = 1_120_000_000L,
            role = Role.PLANNER,
            downloadUrl = "https://huggingface.co/bartowski/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            notes = "Compact fast planner for step-by-step architecture",
        ),
        ModelEntry(
            id = "deepseek-coder-1.3b-q4km",
            displayName = "DeepSeek-Coder 1.3B",
            quant = "Q4_K_M",
            sizeBytes = 890_000_000L,
            role = Role.CODER,
            downloadUrl = "https://huggingface.co/TheBloke/deepseek-coder-1.3b-instruct-GGUF/resolve/main/deepseek-coder-1.3b-instruct.Q4_K_M.gguf",
            notes = "Ultra-lightweight coder for 4 GB RAM devices",
        ),
        ModelEntry(
            id = "qwen2.5-coder-7b-q4km",
            displayName = "Qwen2.5-Coder 7B Instruct",
            quant = "Q4_K_M",
            sizeBytes = 4_680_000_000L,
            role = Role.CODER,
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-Coder-7B-Instruct-GGUF/resolve/main/qwen2.5-coder-7b-instruct-q4_k_m.gguf",
            needsFlagshipRam = true,
            notes = "Flagship 12 GB+ RAM only (blocked on lower RAM)",
        ),
        ModelEntry(
            id = "deepseek-r1-distill-7b-q4km",
            displayName = "DeepSeek-R1-Distill 7B",
            quant = "Q4_K_M",
            sizeBytes = 4_720_000_000L,
            role = Role.PLANNER,
            downloadUrl = "https://huggingface.co/bartowski/DeepSeek-R1-Distill-Qwen-7B-GGUF/resolve/main/DeepSeek-R1-Distill-Qwen-7B-Q4_K_M.gguf",
            needsFlagshipRam = true,
            notes = "Flagship 12 GB+ RAM planner",
        ),
    )

    fun byId(id: String): ModelEntry? = entries.firstOrNull { it.id == id }
    fun defaultCoder(): ModelEntry = entries.first { it.id == "qwen2.5-coder-3b-q4km" }
    fun defaultPlanner(): ModelEntry = entries.first { it.id == "deepseek-r1-distill-qwen-1.5b-q4km" }
}
