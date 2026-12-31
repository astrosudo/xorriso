import md.alpinebox.core.*
var bad = 0
fun check(n: String, ok: Boolean) { println((if (ok) "PASS " else "FAIL ") + n); if (!ok) bad++ }
fun main() {
    val all = Controls.presets
    val back = Controls.decode(Controls.encode(all))
    check("round trip", back.map { it.copy(preset = true) } == all)
    check("latch kept", back.first { it.name == "Minimal" }.rows[0].any { it.label == "Ctrl" && it.latch })
    check("extended code", Keys.fromHex("E048") == 0xC8 && Keys.fromHex("1D") == 0x1D)
    check("catalog codes valid", Controls.catalog.all { Regex("(E0)?[0-9A-F]{2}").matches(it.hex) })
    check("catalog A", Controls.catalog.first { it.label == "A" }.hex == "1E")
    check("catalog F1", Controls.catalog.first { it.label == "F1" }.hex == "3B")
    check("catalog F10", Controls.catalog.first { it.label == "F10" }.hex == "44")
    check("junk ignored", Controls.decode("garbage\n@X\nfoo bar=ZZ ok=1C\n\n@Y").let { it.size == 2 && it[0].rows == listOf(listOf(KeyDef("ok", "1C"))) && it[1].rows.isEmpty() })
    check("label clean", Controls.cleanLabel("a b=c!") == "a_b_c_")
    check("unique", Controls.uniqueName("Minimal", listOf("Minimal", "Minimal 2")) == "Minimal 3")
    check("preset labels survive", all.all { s -> s.rows.flatten().all { it.label == Controls.cleanLabel(it.label) } })
    if (bad > 0) System.exit(1)
}
