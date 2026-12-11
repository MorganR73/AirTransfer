package com.airtransfer

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Protokol transfer AirTransfer di atas payload BYTES Nearby.
 *
 * Isi dipotong (~28 KB) dan tiap potongan dienkripsi AES-256-GCM dengan kunci acak sekali pakai.
 * Potongan boleh dikirim lebih dulu selagi kepalan dibawa; KUNCI baru diberikan saat penerima
 * "melepas" (tangan terbuka). Sebelum itu penerima hanya memegang data terenkripsi.
 *
 * Pesan (byte pertama = tipe):
 *   META    pengirim -> penerima : id(8) total(4) totalBytes(4) kind(1)
 *   CHUNK   pengirim -> penerima : index(4) iv(12) ciphertext+tag
 *   KEY     pengirim -> penerima : id(8) key(32)
 *   RELEASE penerima -> pengirim : (kosong)
 *   CANCEL  penerima -> pengirim : (kosong)
 */
object Transfer {

    const val KIND_IMAGE: Byte = 0
    const val KIND_LINK: Byte = 1

    const val MSG_META: Byte = 0x4D
    const val MSG_CHUNK: Byte = 0x43
    const val MSG_KEY: Byte = 0x4B
    const val MSG_RELEASE: Byte = 0x52
    const val MSG_CANCEL: Byte = 0x58

    // ---- Mode berkas (payload FILE Nearby; tidak ada prefetch, data baru mengalir setelah penerima terpilih) ----
    //   OFFER   pengirim -> penerima : count(2) { payloadId(8) size(8) nameLen(2) name mimeLen(2) mime }*
    //   ACCEPT  penerima -> pengirim : (kosong)  setuju (otomatis bila <= 100 MB, selain itu setelah konfirmasi)
    //   DECLINE penerima -> pengirim : (kosong)
    //   DONE    penerima -> pengirim : (kosong)  semua berkas sudah tersimpan
    const val MSG_OFFER: Byte = 0x4F
    const val MSG_ACCEPT: Byte = 0x41
    const val MSG_DECLINE: Byte = 0x44
    const val MSG_DONE: Byte = 0x45

    private const val MAX_FILES = 64
    private const val MAX_OFFER_TOTAL = 1L shl 40 // batas kewajaran 1 TB

    private const val CHUNK_PLAIN_SIZE = 28 * 1024
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128
    private const val KEY_SIZE = 32

    // Batas keamanan di sisi penerima (mencegah pengirim nakal menghabiskan memori).
    private const val MAX_TOTAL_BYTES = 25 * 1024 * 1024
    private const val MAX_CHUNKS = 1_200

    private val random = SecureRandom()

    class Prepared(
        val id: Long,
        val key: ByteArray,
        val kind: Byte,
        val totalBytes: Int,
        /** Pesan CHUNK lengkap, siap kirim. */
        val chunks: List<ByteArray>
    )

    class Meta(val id: Long, val total: Int, val totalBytes: Int, val kind: Byte)

    class Chunk(val index: Int, val iv: ByteArray, val cipher: ByteArray)

    private fun aad(id: Long, index: Int, total: Int): ByteArray =
        ByteBuffer.allocate(16).putLong(id).putInt(index).putInt(total).array()

    fun prepare(kind: Byte, data: ByteArray): Prepared {
        val key = ByteArray(KEY_SIZE).also { random.nextBytes(it) }
        val id = random.nextLong()
        val total = maxOf(1, (data.size + CHUNK_PLAIN_SIZE - 1) / CHUNK_PLAIN_SIZE)
        val secret = SecretKeySpec(key, "AES")

        val chunks = ArrayList<ByteArray>(total)
        for (i in 0 until total) {
            val from = i * CHUNK_PLAIN_SIZE
            val to = minOf(data.size, from + CHUNK_PLAIN_SIZE)

            val iv = ByteArray(IV_SIZE).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad(id, i, total))
            val ct = cipher.doFinal(data, from, to - from)

            chunks.add(
                ByteBuffer.allocate(1 + 4 + IV_SIZE + ct.size)
                    .put(MSG_CHUNK)
                    .putInt(i)
                    .put(iv)
                    .put(ct)
                    .array()
            )
        }
        return Prepared(id, key, kind, data.size, chunks)
    }

    fun metaMessage(p: Prepared): ByteArray =
        ByteBuffer.allocate(1 + 8 + 4 + 4 + 1)
            .put(MSG_META)
            .putLong(p.id)
            .putInt(p.chunks.size)
            .putInt(p.totalBytes)
            .put(p.kind)
            .array()

    fun keyMessage(p: Prepared): ByteArray =
        ByteBuffer.allocate(1 + 8 + KEY_SIZE)
            .put(MSG_KEY)
            .putLong(p.id)
            .put(p.key)
            .array()

    fun parseMeta(msg: ByteArray): Meta? {
        if (msg.size != 18 || msg[0] != MSG_META) return null
        val b = ByteBuffer.wrap(msg)
        b.get()
        val id = b.long
        val total = b.int
        val totalBytes = b.int
        val kind = b.get()
        if (total < 1 || total > MAX_CHUNKS) return null
        if (totalBytes < 0 || totalBytes > MAX_TOTAL_BYTES) return null
        if (kind != KIND_IMAGE && kind != KIND_LINK) return null
        return Meta(id, total, totalBytes, kind)
    }

    fun parseChunk(msg: ByteArray): Chunk? {
        if (msg.size < 1 + 4 + IV_SIZE + 16 + 1 || msg[0] != MSG_CHUNK) return null
        val b = ByteBuffer.wrap(msg)
        b.get()
        val index = b.int
        if (index < 0 || index >= MAX_CHUNKS) return null
        val iv = ByteArray(IV_SIZE)
        b.get(iv)
        val cipher = ByteArray(b.remaining())
        b.get(cipher)
        return Chunk(index, iv, cipher)
    }

    /** Mengembalikan (id, kunci) atau null. */
    fun parseKey(msg: ByteArray): Pair<Long, ByteArray>? {
        if (msg.size != 1 + 8 + KEY_SIZE || msg[0] != MSG_KEY) return null
        val b = ByteBuffer.wrap(msg)
        b.get()
        val id = b.long
        val key = ByteArray(KEY_SIZE)
        b.get(key)
        return Pair(id, key)
    }

    /** Dekripsi semua potongan berurutan. Null kalau ada yang hilang, rusak, atau kunci salah. */
    fun decryptAll(meta: Meta, key: ByteArray, chunks: Map<Int, Chunk>): ByteArray? {
        return try {
            val secret = SecretKeySpec(key, "AES")
            val out = ByteArrayOutputStream(maxOf(meta.totalBytes, 32))
            for (i in 0 until meta.total) {
                val c = chunks[i] ?: return null
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, c.iv))
                cipher.updateAAD(aad(meta.id, i, meta.total))
                out.write(cipher.doFinal(c.cipher))
            }
            val result = out.toByteArray()
            if (result.size != meta.totalBytes) null else result
        } catch (e: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------
    // Mode berkas
    // ------------------------------------------------------------------

    class OfferFile(val payloadId: Long, val size: Long, val name: String, val mime: String)

    private fun utf8Clip(s: String, maxBytes: Int): ByteArray {
        var end = s.length
        var bytes = s.toByteArray(Charsets.UTF_8)
        while (bytes.size > maxBytes && end > 0) {
            end--
            bytes = s.substring(0, end).toByteArray(Charsets.UTF_8)
        }
        return bytes
    }

    fun offerMessage(files: List<OfferFile>): ByteArray {
        val names = files.map { utf8Clip(it.name, 200) }
        val mimes = files.map { utf8Clip(it.mime, 100) }
        var size = 1 + 2
        for (i in files.indices) size += 8 + 8 + 2 + names[i].size + 2 + mimes[i].size

        val b = ByteBuffer.allocate(size)
        b.put(MSG_OFFER)
        b.putShort(files.size.toShort())
        for (i in files.indices) {
            b.putLong(files[i].payloadId)
            b.putLong(files[i].size)
            b.putShort(names[i].size.toShort())
            b.put(names[i])
            b.putShort(mimes[i].size.toShort())
            b.put(mimes[i])
        }
        return b.array()
    }

    /** Nama berkas dari jaringan tidak dipercaya: buang pemisah jalur dan karakter kontrol. */
    fun sanitizeFileName(raw: String): String {
        var n = raw.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trim().trim('.')
        if (n.isEmpty()) n = "berkas"
        if (n.length > 120) {
            val dot = n.lastIndexOf('.')
            val ext = if (dot > 0 && n.length - dot <= 12) n.substring(dot) else ""
            n = n.take(120 - ext.length) + ext
        }
        return n
    }

    fun parseOffer(msg: ByteArray): List<OfferFile>? {
        return try {
            if (msg.size < 3 || msg[0] != MSG_OFFER) return null
            val b = ByteBuffer.wrap(msg)
            b.get()
            val count = b.short.toInt() and 0xFFFF
            if (count < 1 || count > MAX_FILES) return null

            val out = ArrayList<OfferFile>(count)
            var total = 0L
            for (i in 0 until count) {
                if (b.remaining() < 8 + 8 + 2) return null
                val id = b.long
                val size = b.long
                if (size < 0L) return null

                val nl = b.short.toInt() and 0xFFFF
                if (nl > 255 || nl > b.remaining()) return null
                val nb = ByteArray(nl)
                b.get(nb)

                if (b.remaining() < 2) return null
                val ml = b.short.toInt() and 0xFFFF
                if (ml > 255 || ml > b.remaining()) return null
                val mb = ByteArray(ml)
                b.get(mb)

                total += size
                if (total < 0L || total > MAX_OFFER_TOTAL) return null

                val mime = String(mb, Charsets.UTF_8).ifBlank { "application/octet-stream" }
                out.add(OfferFile(id, size, sanitizeFileName(String(nb, Charsets.UTF_8)), mime))
            }
            out
        } catch (e: Exception) {
            null
        }
    }
}
