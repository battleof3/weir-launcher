plugins {
    id("com.android.application") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
}

/**
 * Task 011 C4: no signing key is in the repository. A development key is made on this machine when none is there yet and kept in
 * ~/.weir-dev-keys (or -PdevKeys=<dir>) for later builds, so that they install over each other; its password is random and lies beside
 * it. It proves nothing about who made a build. Modules get (keystore, password); the alias is the key's name.
 */
val devKeyDir = File((findProperty("devKeys") as String?) ?: (System.getProperty("user.home") + "/.weir-dev-keys"))
extra["devKeyDir"] = devKeyDir
extra["devKey"] = fun(name: String): Pair<File, String> {
    val store = devKeyDir.resolve("$name.keystore"); val word = devKeyDir.resolve("$name.password")
    if (!store.exists() || !word.exists()) {
        devKeyDir.mkdirs()
        val pass = ByteArray(18).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val tmp = File.createTempFile(name, ".tmp", devKeyDir).also { it.delete() }
        val p = ProcessBuilder(System.getProperty("java.home") + "/bin/keytool", "-genkeypair", "-keystore", tmp.path, "-storetype", "PKCS12", "-alias", name,
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "14600", "-dname", "CN=Weir development $name", "-storepass:env", "WEIR_KEY_WORD", "-keypass:env", "WEIR_KEY_WORD")
            .redirectErrorStream(true).also { it.environment()["WEIR_KEY_WORD"] = pass }.start()
        val said = p.inputStream.bufferedReader().readText()
        if (p.waitFor() != 0) throw GradleException("could not make the development key $name: $said")
        word.writeText(pass)
        for (f in listOf(tmp, word)) { f.setReadable(false, false); f.setReadable(true, true); f.setWritable(false, false); f.setWritable(true, true) }
        if (!tmp.renameTo(store)) throw GradleException("could not keep the development key $name in $devKeyDir")
        logger.lifecycle("Made the development key $store")
    }
    return store to word.readText().trim()
}
