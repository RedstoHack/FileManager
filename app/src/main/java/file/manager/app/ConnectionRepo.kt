package file.manager.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts saved server passwords with an Android Keystore AES key (falls back to base64 if Keystore fails). */
object Crypto {
    private const val ALIAS = "fm_conn_key"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return kg.generateKey()
    }

    fun encrypt(plain: String): String = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        val enc = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        "enc:" + Base64.encodeToString(iv + enc, Base64.NO_WRAP)
    } catch (e: Exception) {
        "plain:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun decrypt(s: String): String = try {
        when {
            s.startsWith("plain:") -> String(Base64.decode(s.substring(6), Base64.NO_WRAP), Charsets.UTF_8)
            s.startsWith("enc:") -> {
                val all = Base64.decode(s.substring(4), Base64.NO_WRAP)
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12))
                String(c.doFinal(all, 12, all.size - 12), Charsets.UTF_8)
            }
            else -> s
        }
    } catch (e: Exception) {
        ""
    }
}

class ConnectionRepo(ctx: Context) {
    private val sp = ctx.getSharedPreferences("connections", Context.MODE_PRIVATE)
    private val _list = MutableStateFlow(load())
    val list: StateFlow<List<Connection>> = _list

    private fun load(): List<Connection> = try {
        val arr = JSONArray(sp.getString("list", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Connection(
                id = o.getString("id"),
                name = o.optString("name"),
                protocol = runCatching { Protocol.valueOf(o.getString("protocol")) }.getOrDefault(Protocol.SFTP),
                host = o.getString("host"),
                port = o.optInt("port", 22),
                user = o.optString("user"),
                password = Crypto.decrypt(o.optString("password")),
                domain = o.optString("domain"),
                path = o.optString("path"),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun upsert(c: Connection) {
        val cur = _list.value.toMutableList()
        val i = cur.indexOfFirst { it.id == c.id }
        if (i >= 0) cur[i] = c else cur.add(c)
        set(cur)
    }

    fun remove(id: String) = set(_list.value.filter { it.id != id })

    private fun set(l: List<Connection>) {
        _list.value = l
        val arr = JSONArray()
        l.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("protocol", c.protocol.name)
                    .put("host", c.host)
                    .put("port", c.port)
                    .put("user", c.user)
                    .put("password", Crypto.encrypt(c.password))
                    .put("domain", c.domain)
                    .put("path", c.path),
            )
        }
        sp.edit().putString("list", arr.toString()).apply()
    }
}
