package com.lucid.player

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView

/**
 * Một dòng trong danh sách. tag dùng để nhận biết khi bấm:
 * song:<id>, artist:<tên>, album:<id>, pl:<id>, recent, added, folders, new, fav
 */
class Row(
    val tag: String,
    val title: String,
    val subtitle: String,
    val trailing: String = "",
    val thumb: Song? = null,
    val placeholder: Int = 0,
    val section: Boolean = false
)

class SongAdapter(private val ctx: Context) : BaseAdapter() {

    private var rows: List<Row> = emptyList()
    private var playingTag: String = ""
    private var accentColor: Int = Palette.DEFAULT

    fun setRows(list: List<Row>) {
        rows = list
        notifyDataSetChanged()
    }

    fun setPlaying(tag: String) {
        if (tag != playingTag) {
            playingTag = tag
            notifyDataSetChanged()
        }
    }

    fun setAccentColor(color: Int) {
        accentColor = color
        notifyDataSetChanged()
    }

    override fun getCount(): Int = rows.size

    override fun getItem(position: Int): Row = rows[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getViewTypeCount(): Int = 2

    override fun getItemViewType(position: Int): Int = if (rows[position].section) 1 else 0

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val row = rows[position]
        val inflater = LayoutInflater.from(ctx)

        if (row.section) {
            val sv = convertView ?: inflater.inflate(R.layout.item_section, parent, false)
            sv.findViewById<TextView>(R.id.sectionTitle).text = row.title
            return sv
        }

        val v = convertView ?: inflater.inflate(R.layout.item_song, parent, false)
        val title = v.findViewById<TextView>(R.id.songTitle)
        title.text = row.title
        title.setTextColor(if (row.tag == playingTag) accentColor else Color.WHITE)
        v.findViewById<TextView>(R.id.songArtist).text = row.subtitle

        val trailing = v.findViewById<TextView>(R.id.songDuration)
        trailing.text = row.trailing
        trailing.visibility = if (row.trailing.isEmpty()) View.GONE else View.VISIBLE

        val iv = v.findViewById<ImageView>(R.id.songThumb)
        val song = row.thumb
        if (song == null && row.placeholder == 0) {
            iv.visibility = View.GONE
        } else {
            iv.visibility = View.VISIBLE
            val pad = (11 * ctx.resources.displayMetrics.density).toInt()
            iv.scaleType = ImageView.ScaleType.CENTER_INSIDE
            iv.setPadding(pad, pad, pad, pad)
            iv.setImageResource(if (row.placeholder != 0) row.placeholder else R.drawable.ic_music_note)
            iv.tag = song?.id ?: -1L
            if (song != null) {
                Thumbs.load(ctx, song) { bmp ->
                    if (bmp != null && iv.tag == song.id) {
                        iv.setPadding(0, 0, 0, 0)
                        iv.scaleType = ImageView.ScaleType.CENTER_CROP
                        iv.setImageBitmap(bmp)
                    }
                }
            }
        }
        return v
    }
}
