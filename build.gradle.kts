plugins {
    id("com.android.application") version "8.2.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
}
python3 -c '
p = "app/src/main/java/com/example/autodialer/FloatingControlService.kt"
s = open(p).read()

for v in ["V18.1", "V18", "V19"]:
    s = s.replace(f"{v} โทร:", "V20 โทร:")

    if "onTriggerSign" not in s:
        s = s.replace("var onAutoStop: ((String) -> Unit)? = null", "var onAutoStop: ((String) -> Unit)? = null\n    var onTriggerSign: (() -> Unit)? = null")

        # เปลี่ยนปุ่ม งาน: ให้เปลี่ยนสีตามโหมด (เขียว=Non-COD, ส้ม=COD)
        old_f = """addView(miniBtn("งาน: ทั้งหมด").apply { setOnClickListener { fIdx = (fIdx + 1) % 3; AutoCallState.filterMode = jobTypes[fIdx]; text = "งาน: ${jobTypes[fIdx]}" } })"""
        new_f = """addView(miniBtn("งาน: ทั้งหมด").apply { setOnClickListener { fIdx = (fIdx + 1) % 3; AutoCallState.filterMode = jobTypes[fIdx]; text = "งาน: ${jobTypes[fIdx]}"; background = pill(if (fIdx == 1) "#2E7D32" else if (fIdx == 2) "#EF6C00" else "#2B2B2B", 8f, "#444444") } })"""
        s = s.replace(old_f, new_f)

        # เพิ่มปุ่ม ✍️ เซ็นรับ ในแถวที่ 3 (ถ้ายังไม่มี)
        if "เซ็นรับ" not in s:
            old_r3 = """addView(miniBtn("🔊 ลำโพง: เปิด").apply { setOnClickListener { AutoCallState.autoSpeaker = !AutoCallState.autoSpeaker; text = if (AutoCallState.autoSpeaker) "🔊 ลำโพง: เปิด" else "🔇 ลำโพง: ปิด" } })"""
                new_r3 = old_r3 + """\n            addView(miniBtn("✍️ เซ็นรับ", "#1565C0", "#FFFFFF").apply { setOnClickListener { AutoCallState.onTriggerSign?.invoke() } })"""
                    s = s.replace(old_r3, new_r3)

                    open(p, "w").write(s)
                    '
                    