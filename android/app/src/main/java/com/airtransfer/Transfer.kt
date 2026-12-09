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
}
