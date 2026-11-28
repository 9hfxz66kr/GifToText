package com.github.yournamehere

import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.aliucord.annotations.AliucordPlugin
import com.aliucord.entities.Plugin
import com.aliucord.patcher.*
import com.discord.widgets.chat.list.adapter.WidgetChatListAdapterItemAttachment
import com.discord.widgets.chat.list.adapter.WidgetChatListAdapterItemEmbed
import com.discord.widgets.chat.list.entries.ChatListEntry
import java.util.WeakHashMap

@AliucordPlugin(requiresRestart = false)
@Suppress("unused")
class GifToText : Plugin() {

    private class Saved(val visibilities: IntArray, val label: TextView)

    private val saved = WeakHashMap<ViewGroup, Saved>()

    private val gifRegex = Regex("type=gifv|image/gif|\\.gif(?![a-z0-9])|tenor\\.com|giphy\\.com")

    override fun start(context: Context) {
        val types = arrayOf<Class<*>>(Int::class.java, ChatListEntry::class.java)

        // 描画前: 前回の置き換えを元に戻す(使い回されるビュー対策)
        patcher.before<WidgetChatListAdapterItemEmbed>("onConfigure", *types) {
            restore(itemView as? ViewGroup)
        }
        patcher.before<WidgetChatListAdapterItemAttachment>("onConfigure", *types) {
            restore(itemView as? ViewGroup)
        }

        // 描画後: GIFなら「gif」の文字に置き換える
        patcher.after<WidgetChatListAdapterItemEmbed>("onConfigure", *types) { param ->
            replaceIfGif(itemView as? ViewGroup, param.args[1], "MessageEmbed")
        }
        patcher.after<WidgetChatListAdapterItemAttachment>("onConfigure", *types) { param ->
            replaceIfGif(itemView as? ViewGroup, param.args[1], "MessageAttachment")
        }
    }

    override fun stop(context: Context) {
        patcher.unpatchAll()
    }

    private fun restore(root: ViewGroup?) {
        if (root == null) return
        val s = saved.remove(root) ?: return
        root.removeView(s.label)
        for (i in s.visibilities.indices) {
            root.getChildAt(i)?.visibility = s.visibilities[i]
        }
    }

    private fun replaceIfGif(root: ViewGroup?, entry: Any?, typeSuffix: String) {
        if (root == null) return
        val text = findPartText(entry, typeSuffix)?.lowercase() ?: return
        if (!gifRegex.containsMatchIn(text)) return

        restore(root)

        val visibilities = IntArray(root.childCount) { root.getChildAt(it).visibility }
        for (i in 0 until root.childCount) {
            root.getChildAt(i).visibility = View.GONE
        }

        val density = root.resources.displayMetrics.density
        val label = TextView(root.context).apply {
            this.text = "gif"
            textSize = 14f
            setTextColor(Color.parseColor("#8E9297"))
            setPadding((72 * density).toInt(), (4 * density).toInt(), 0, (4 * density).toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        root.addView(label)
        saved[root] = Saved(visibilities, label)
    }

    // エントリ内の MessageEmbed / MessageAttachment を探して文字列化する
    private fun findPartText(entry: Any?, typeSuffix: String): String? {
        if (entry == null) return null
        var c: Class<*>? = entry.javaClass
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                try {
                    f.isAccessible = true
                    val v = f.get(entry) ?: continue
                    if (v.javaClass.name.endsWith(typeSuffix)) return v.toString()
                } catch (_: Throwable) {
                }
            }
            c = c.superclass
        }
        return null
    }
}
