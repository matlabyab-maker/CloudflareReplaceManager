Enter file contents herepackage com.inworking.cloudflaremanager

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Typeface
import android.graphics.Color
import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

class MainActivity : Activity() {
    private lateinit var account: EditText
    private lateinit var worker: EditText
    private lateinit var token: EditText
    private lateinit var status: TextView
    private lateinit var fileLabel: TextView
    private lateinit var connectButton: Button
    private lateinit var replaceButton: Button
    private var selectedUri: Uri? = null
    private var selectedName = ""
    private var connected = false
    private val pickCode = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        loadSaved()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 24)
            setBackgroundColor(Color.rgb(246, 248, 251))
        }
        val title = TextView(this).apply {
            text = "Cloudflare Replace Manager"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(30, 55, 85))
            gravity = Gravity.CENTER
        }
        root.addView(title, lp(-1, -2))
        root.addView(label("Account ID"))
        account = field("Cloudflare Account ID")
        root.addView(account, lp(-1, -2))
        root.addView(label("Worker Name"))
        worker = field("Exact Worker name")
        root.addView(worker, lp(-1, -2))
        root.addView(label("API Token"))
        token = field("Token with Workers Scripts Write permission", true)
        root.addView(token, lp(-1, -2))

        connectButton = Button(this).apply {
            text = "CONNECT"
            setOnClickListener { connect() }
        }
        root.addView(connectButton, lp(-1, -2))

        val divider = View(this).apply { setBackgroundColor(Color.LTGRAY) }
        root.addView(divider, lp(-1, 1))
        val pick = Button(this).apply {
            text = "SELECT index.js"
            setOnClickListener { chooseFile() }
        }
        root.addView(pick, lp(-1, -2))
        fileLabel = TextView(this).apply {
            text = "Selected file: none"
            textSize = 14f
            setTextColor(Color.DKGRAY)
            tag = "fileLabel"
        }
        root.addView(fileLabel, lp(-1, -2))

        replaceButton = Button(this).apply {
            text = "REPLACE"
            isEnabled = false
            setOnClickListener { replaceWorker() }
        }
        root.addView(replaceButton, lp(-1, -2))

        status = TextView(this).apply {
            text = "Status: Not connected"
            textSize = 14f
            setTextColor(Color.rgb(40, 65, 90))
            setPadding(8, 18, 8, 8)
        }
        root.addView(status, lp(-1, -2))

        val note = TextView(this).apply {
            text = "This first version only connects to one existing Worker and replaces its index.js module. It does not manage folders, Secrets, or other project files. Keep a backup before replacing."
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(8, 14, 8, 8)
        }
        root.addView(note, lp(-1, -2))
        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(w, h).apply {
        bottomMargin = 10
    }

    private fun label(s: String) = TextView(this).apply {
        text = s
        textSize = 14f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.DKGRAY)
    }

    private fun field(hintText: String, password: Boolean = false) = EditText(this).apply {
        hint = hintText
        textSize = 15f
        setSingleLine(true)
        if (password) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        else inputType = android.text.InputType.TYPE_CLASS_TEXT
        setPadding(12, 8, 12, 8)
    }

    private fun setStatus(message: String, good: Boolean? = null) {
        runOnUiThread {
            status.text = "Status: $message"
            status.setTextColor(when (good) {
                true -> Color.rgb(20, 120, 60)
                false -> Color.rgb(180, 35, 35)
                else -> Color.rgb(40, 65, 90)
            })
        }
    }

    private fun valuesValid(): Boolean {
        if (account.text.toString().trim().isEmpty() ||
            worker.text.toString().trim().isEmpty() ||
            token.text.toString().trim().isEmpty()) {
            setStatus("Enter Account ID, Worker Name and API Token.", false)
            return false
        }
        if (!worker.text.toString().trim().matches(Regex("[A-Za-z0-9_-]{1,63}"))) {
            setStatus("Worker name contains invalid characters.", false)
            return false
        }
        return true
    }

    private fun connect() {
        if (!valuesValid()) return
        connectButton.isEnabled = false
        replaceButton.isEnabled = false
        setStatus("Connecting to Cloudflare…")
        Thread {
            try {
                val path = "/accounts/${account.text.toString().trim()}/workers/scripts/${worker.text.toString().trim()}"
                val result = request("GET", path, token.text.toString(), null)
                if (result.first in 200..299) {
                    connected = true
                    saveCredentials()
                    runOnUiThread { replaceButton.isEnabled = selectedUri != null }
                    setStatus("Connected. Existing Worker found.", true)
                } else {
                    connected = false
                    setStatus(apiMessage(result.second, result.first), false)
                }
            } catch (e: Exception) {
                connected = false
                setStatus("Connection failed: ${e.message ?: "network error"}", false)
            } finally {
                runOnUiThread { connectButton.isEnabled = true }
            }
        }.start()
    }

    private fun chooseFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, pickCode)
    }

    @Deprecated("Deprecated by Android but retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val name = displayName(uri)
            if (!name.equals("index.js", ignoreCase = true)) {
                setStatus("Please select a file named exactly index.js.", false)
                return
            }
            selectedUri = uri
            selectedName = name
            fileLabel.text = "Selected file: $selectedName"
            replaceButton.isEnabled = connected
            setStatus("index.js selected. Connect if not already connected.")
        }
    }

    private fun displayName(uri: Uri): String {
        var result = "index.js"
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) result = c.getString(i)
        }
        return result
    }

    private fun replaceWorker() {
        if (!connected) { setStatus("Connect first.", false); return }
        val uri = selectedUri ?: run { setStatus("Select index.js first.", false); return }
        replaceButton.isEnabled = false
        connectButton.isEnabled = false
        setStatus("Uploading index.js to Cloudflare…")
        Thread {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw Exception("Could not read selected file.")
                if (bytes.isEmpty()) throw Exception("The selected index.js file is empty.")
                if (bytes.size > 2_000_000) throw Exception("index.js is larger than the 2 MB safety limit.")
                val source = bytes.toString(Charsets.UTF_8)
                if (!source.contains("export default")) {
                    throw Exception("This file does not appear to be a module Worker (export default not found).")
                }
                val boundary = "----InWorking${UUID.randomUUID().toString().replace("-", "")}"
                val metadata = JSONObject().put("main_module", "index.js").toString()
                val body = ByteArrayOutputStream()
                fun write(s: String) { body.write(s.toByteArray(Charsets.UTF_8)) }
                write("--$boundary\r\nContent-Disposition: form-data; name=\"metadata\"\r\nContent-Type: application/json\r\n\r\n$metadata\r\n")
                write("--$boundary\r\nContent-Disposition: form-data; name=\"index.js\"; filename=\"index.js\"\r\nContent-Type: application/javascript+module\r\n\r\n")
                body.write(bytes)
                write("\r\n--$boundary--\r\n")

                val path = "/accounts/${account.text.toString().trim()}/workers/scripts/${worker.text.toString().trim()}/content"
                val result = request("PUT", path, token.text.toString(), body.toByteArray(), "multipart/form-data; boundary=$boundary")
                if (result.first in 200..299 && JSONObject(result.second).optBoolean("success", true)) {
                    setStatus("REPLACE successful. Cloudflare accepted the new Worker code.", true)
                } else {
                    setStatus("Replace failed: ${apiMessage(result.second, result.first)}", false)
                }
            } catch (e: Exception) {
                setStatus("Replace failed: ${e.message ?: "unknown error"}", false)
            } finally {
                runOnUiThread {
                    connectButton.isEnabled = true
                    replaceButton.isEnabled = connected && selectedUri != null
                }
            }
        }.start()
    }

    private fun request(method: String, path: String, apiToken: String, body: ByteArray?, contentType: String = "application/json"): Pair<Int, String> {
        val conn = (URL("https://api.cloudflare.com/client/v4$path").openConnection() as HttpURLConnection)
        conn.requestMethod = method
        conn.connectTimeout = 20000
        conn.readTimeout = 45000
        conn.setRequestProperty("Authorization", "Bearer $apiToken")
        conn.setRequestProperty("Accept", "application/json")
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", contentType)
            conn.outputStream.use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        return code to text
    }

    private fun apiMessage(body: String, code: Int): String {
        return try {
            val j = JSONObject(body)
            val errors = j.optJSONArray("errors")
            val message = errors?.optJSONObject(0)?.optString("message")
            message?.takeIf { it.isNotBlank() } ?: "Cloudflare API error (HTTP $code). Check Account ID, Worker name and token permissions."
        } catch (_: Exception) {
            "Cloudflare API error (HTTP $code). Check Account ID, Worker name and token permissions."
        }
    }

    // AES-GCM encrypted local storage using Android Keystore; token is never logged or displayed.
    private fun key(): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey("cf_manager_key", null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            "cf_manager_key",
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        return android.util.Base64.encodeToString(iv + encrypted, android.util.Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val all = android.util.Base64.decode(value, android.util.Base64.NO_WRAP)
        val iv = all.copyOfRange(0, 12)
        val encrypted = all.copyOfRange(12, all.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    private fun saveCredentials() {
        val prefs = getSharedPreferences("cf_manager", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("account", account.text.toString().trim())
            .putString("worker", worker.text.toString().trim())
            .putString("token_enc", encrypt(token.text.toString()))
            .apply()
    }

    private fun loadSaved() {
        val prefs = getSharedPreferences("cf_manager", Context.MODE_PRIVATE)
        account.setText(prefs.getString("account", ""))
        worker.setText(prefs.getString("worker", ""))
        val enc = prefs.getString("token_enc", null)
        if (!enc.isNullOrBlank()) {
            try { token.setText(decrypt(enc)) } catch (_: Exception) {
                setStatus("Saved token could not be decrypted. Enter it again.", false)
            }
        }
    }
}
