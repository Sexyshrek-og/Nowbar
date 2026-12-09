package com.nowbar.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private val pickSongs = 7

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.RECORD_AUDIO), 1)
        else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)

        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad * 2, pad, pad) }
        fun title(t: String) = root.addView(TextView(this).apply { text = t; textSize = 22f; setPadding(0, pad / 2, 0, pad / 4) })
        fun btn(t: String, f: () -> Unit) = root.addView(Button(this).apply { text = t; setOnClickListener { f() } },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        title("Nowbar")
        btn("Start 5 minute timer") { NowBarService.send(this, NowBarService.A_TIMER) { putExtra("min", 5) } }
        btn("Start stopwatch") { NowBarService.send(this, NowBarService.A_STOPWATCH) }
        btn("Start delivery live activity") { NowBarService.send(this, NowBarService.A_LIVE_START) }
        btn("Next live step") { NowBarService.send(this, NowBarService.A_LIVE_NEXT) }
        btn("Add songs and play") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).addCategory(Intent.CATEGORY_OPENABLE), pickSongs)
        }
        btn("Start voice recording") { NowBarService.send(this, NowBarService.A_REC_START) }
        btn("Clear everything") { NowBarService.send(this, NowBarService.A_CLEAR) }
        setContentView(root)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != pickSongs || res != RESULT_OK || data == null) return
        val uris = ArrayList<Uri>()
        data.clipData?.let { for (i in 0 until it.itemCount) uris.add(it.getItemAt(i).uri) } ?: data.data?.let { uris.add(it) }
        uris.forEach { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        NowBarService.send(this, NowBarService.A_MUSIC_ADD) { putParcelableArrayListExtra("uris", uris) }
    }
}
