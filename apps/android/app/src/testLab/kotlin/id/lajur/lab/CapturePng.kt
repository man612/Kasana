package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

// Only used with the host's own 8-bit, non-interlaced PNG output. Preserve
// the original filters and colour space. PNG filters predict each component
// independently, so an opaque alpha channel can be omitted row by row.
internal fun Bitmap.writeCapture(target: File) {
    val original = ByteArrayOutputStream().also { check(compress(Bitmap.CompressFormat.PNG,100,it)) }.toByteArray()
    val input = DataInputStream(ByteArrayInputStream(original))
    val result = ByteArrayOutputStream()
    val output = DataOutputStream(result)
    output.writeLong(input.readLong())
    val stream = ByteArrayOutputStream()
    fun chunk(label:String, data:ByteArray) {
        val type=label.toByteArray(Charsets.US_ASCII)
        output.writeInt(data.size)
        output.write(type)
        output.write(data)
        output.writeInt(CRC32().apply { update(type); update(data) }.value.toInt())
    }
    val row=IntArray(width)
    val opaque=(0 until height).all { y ->
        getPixels(row,0,width,0,y,width,1)
        row.all { it ushr 24 == 255 }
    }
    while (input.available()>0) {
        val count=input.readInt()
        val type=String(ByteArray(4).also { input.readFully(it) },Charsets.US_ASCII)
        val data=ByteArray(count).also { input.readFully(it) }
        input.readInt()
        when (type) {
            "IHDR" -> {
                if (data[8].toInt()!=8 || data[9].toInt()!=6 || data[12].toInt()!=0) {
                    target.writeBytes(original)
                    return
                }
                if (opaque) data[9]=2
                chunk(type,data)
            }
            "sBIT" -> chunk(type,if(opaque) data.copyOf(3) else data)
            "IDAT" -> stream.write(data)
            "IEND" -> break
            else -> chunk(type,data)
        }
    }
    val compressed=ByteArrayOutputStream()
    val encoder=Deflater(Deflater.BEST_COMPRESSION)
    try {
        DeflaterOutputStream(compressed,encoder).use { packed ->
            DataInputStream(InflaterInputStream(stream.toByteArray().inputStream())).use { rows ->
                val scan=ByteArray(1+4*width)
                repeat(height) {
                    rows.readFully(scan)
                    if (opaque) for (x in 0 until width) {
                        val start=1+4*x
                        val dest=1+3*x
                        scan[dest]=scan[start]
                        scan[dest+1]=scan[start+1]
                        scan[dest+2]=scan[start+2]
                    }
                    packed.write(scan,0,if (opaque) 1+3*width else scan.size)
                }
                check(rows.read()==-1)
            }
        }
    } finally { encoder.end() }
    // On text-heavy surfaces a filter-free row often compresses better than
    // Skia's predictor. Only opaque captures qualify. The same full pixel
    // comparison below is mandatory for either encoding.
    val raw=ByteArrayOutputStream()
    if (opaque) {
        val deflater=Deflater(Deflater.BEST_COMPRESSION)
        try {
            DeflaterOutputStream(raw,deflater).use { out ->
                val rgb=ByteArray(1+3*width)
                for(y in 0 until height) {
                    getPixels(row,0,width,0,y,width,1)
                    for(x in row.indices) {
                        val pixel=row[x]
                        rgb[1+3*x]=(pixel ushr 16).toByte()
                        rgb[2+3*x]=(pixel ushr 8).toByte()
                        rgb[3+3*x]=pixel.toByte()
                    }
                    out.write(rgb)
                }
            }
        } finally { deflater.end() }
    }
    // Preserve RGB bytes on text rows. Encode identical rows with PNG Up:
    // a repeated scanline becomes zeros, even when it contains complex artwork.
    // Compare complete streams and keep the smallest lossless candidate.
    val repeated=ByteArrayOutputStream()
    if(opaque){
        val deflater=Deflater(Deflater.BEST_COMPRESSION)
        try {
            DeflaterOutputStream(repeated,deflater).use { out ->
                val prior=IntArray(width)
                val same=ByteArray(1+3*width).also{it[0]=2}
                val rgb=ByteArray(same.size)
                for(y in 0 until height){
                    getPixels(row,0,width,0,y,width,1)
                    if(y>0 && row.contentEquals(prior))out.write(same)
                    else{
                        for(x in row.indices){
                            val pixel=row[x]
                            rgb[1+3*x]=(pixel ushr 16).toByte()
                            rgb[2+3*x]=(pixel ushr 8).toByte()
                            rgb[3+3*x]=pixel.toByte()
                        }
                        out.write(rgb)
                        row.copyInto(prior)
                    }
                }
            }
        } finally { deflater.end() }
    }
    val data=if(opaque)listOf(raw,repeated,compressed).minBy{it.size()} else compressed
    chunk("IDAT",data.toByteArray())
    chunk("IEND",byteArrayOf())
    val bytes=result.toByteArray()
    val decoded=checkNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
    val other=IntArray(width)
    try {
        for (y in 0 until height) {
            getPixels(row,0,width,0,y,width,1)
            decoded.getPixels(other,0,width,0,y,width,1)
            check(row.contentEquals(other)) { "Changed capture pixels at ${target.name} row $y" }
        }
    } finally { decoded.recycle() }
    target.writeBytes(if (bytes.size<original.size) bytes else original)
}
