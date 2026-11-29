package com.yemg.licensetool

import com.yemg.lector.license.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.UUID
import kotlin.system.exitProcess

@Serializable
data class Entry(val licenseId: String, val holder: String, val deviceCode: String,
                 val devicePublicKey: String, val issuedAt: Long, val status: String = "active")

@Serializable
data class Registry(val entries: MutableList<Entry> = mutableListOf())

private val pretty = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

private fun fail(msg: String): Nothing { System.err.println("ERROR: $msg"); exitProcess(1) }

private fun opts(a: List<String>): Map<String, String> {
    val m = mutableMapOf<String, String>(); var i = 0
    while (i < a.size) {
        val k = a[i]
        if (!k.startsWith("--")) fail("Argumento inesperado: $k")
        val key = k.removePrefix("--")
        if (key == "force") { m[key] = "true"; i++; continue }
        if (i + 1 >= a.size) fail("Falta valor para $k")
        m[key] = a[i + 1]; i += 2
    }
    return m
}

private fun loadRegistry(f: File) =
    if (f.exists()) pretty.decodeFromString(Registry.serializer(), f.readText()) else Registry()

private fun saveRegistry(f: File, r: Registry) = f.writeText(pretty.encodeToString(Registry.serializer(), r))

private fun usage(): Nothing {
    println("""
yemg-license — herramienta OFFLINE de licencias de LECTOR YEMG

  keygen  --dir <carpeta>
  issue   --request <archivo.yemgreq> --master <master.key> --holder "<nombre>"
          [--out <archivo.yemglic>] [--registry registry.json] [--expected-cert <sha256>] [--force]
  list    [--registry registry.json]
  revoke  --license-id <id> [--registry registry.json]
""".trimIndent())
    exitProcess(1)
}

fun main(args: Array<String>) {
    val rest = args.drop(1)
    when (args.firstOrNull()) {
        "keygen" -> keygen(opts(rest))
        "issue" -> issue(opts(rest))
        "list" -> list(opts(rest))
        "revoke" -> revoke(opts(rest))
        else -> usage()
    }
}

private fun keygen(o: Map<String, String>) {
    val dir = File(o["dir"] ?: fail("Falta --dir")); dir.mkdirs()
    val priv = File(dir, "master.key"); val pub = File(dir, "master.pub")
    if (priv.exists()) fail("Ya existe ${priv.path}; no se sobrescribe.")
    val (seed, pk) = MasterKeys.generate()
    priv.writeText(seed + "\n"); pub.writeText(pk + "\n")
    priv.setReadable(false, false); priv.setReadable(true, true); priv.setWritable(false, false)
    println("Clave privada maestra: ${priv.path}  (GUÁRDALA OFFLINE y haz copias; NUNCA en GitHub ni en la APK)")
    println("Clave pública: ${pub.path}")
    println("Copia el contenido de master.pub a app/src/main/assets/master_public.b64 y recompila.")
}

private fun issue(o: Map<String, String>) {
    val reqFile = File(o["request"] ?: fail("Falta --request"))
    val master = File(o["master"] ?: fail("Falta --master")).readText().trim()
    val holder = o["holder"] ?: fail("Falta --holder")
    val regFile = File(o["registry"] ?: "registry.json")

    val req = try { ActivationRequest.parse(reqFile.readText()) } catch (e: Exception) { fail("Solicitud ilegible") }
    try { LicenseIssuer.checkRequest(req) } catch (e: LicenseIssuer.InvalidRequest) { fail(e.message ?: "Solicitud inválida") }

    o["expected-cert"]?.let {
        if (it.filter(Char::isLetterOrDigit).lowercase() != req.appCertSha256.filter(Char::isLetterOrDigit).lowercase())
            fail("La APK que generó la solicitud NO está firmada con el certificado esperado.")
    }

    val code = DeviceIdentity.deviceCode(req.devicePublicKey)
    val reg = loadRegistry(regFile)
    val active = reg.entries.firstOrNull { it.devicePublicKey == req.devicePublicKey && it.status == "active" }
    if (active != null && o["force"] != "true")
        fail("El dispositivo $code ya tiene la licencia activa ${active.licenseId}. Usa --force para reemitir.")

    val id = UUID.randomUUID().toString()
    val lic = LicenseIssuer.issue(req, holder, master, id)
    val out = File(o["out"] ?: "$code.${LicenseConstants.LICENSE_EXT}")
    out.writeText(lic.toJson())
    reg.entries.add(Entry(id, holder, code, req.devicePublicKey, System.currentTimeMillis()))
    saveRegistry(regFile, reg)
    println("Licencia $id emitida para $code ($holder) -> ${out.path}")
}

private fun list(o: Map<String, String>) {
    val reg = loadRegistry(File(o["registry"] ?: "registry.json"))
    if (reg.entries.isEmpty()) { println("Sin licencias emitidas."); return }
    val df = SimpleDateFormat("yyyy-MM-dd HH:mm")
    reg.entries.forEach { println("${it.licenseId}  ${it.status.padEnd(8)} ${it.deviceCode}  ${df.format(Date(it.issuedAt))}  ${it.holder}") }
}

private fun revoke(o: Map<String, String>) {
    val f = File(o["registry"] ?: "registry.json"); val reg = loadRegistry(f)
    val id = o["license-id"] ?: fail("Falta --license-id")
    val i = reg.entries.indexOfFirst { it.licenseId == id }
    if (i < 0) fail("No existe esa licencia")
    reg.entries[i] = reg.entries[i].copy(status = "revoked"); saveRegistry(f, reg)
    println("Licencia $id marcada como revocada en el registro. " +
        "Aviso: la app es offline, así que esto impide reemitirla pero no la apaga en un teléfono que conserve su clave.")
}
