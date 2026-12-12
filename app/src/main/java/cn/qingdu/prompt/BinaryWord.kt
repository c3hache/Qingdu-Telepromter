package cn.qingdu.prompt

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

// Word 97–2003: read only the WordDocument and selected table streams. The
// piece table references non-contiguous regions and may mix ANSI and UTF-16.
internal object BinaryWord {
    fun extract(bytes: ByteArray): String {
        val file = CompoundFile(bytes)
        if (file.contains("EncryptedPackage")) throw ImportError(ENCRYPTED)
        val data = file.stream("WordDocument")
        val fib = data.littleEndian()
        require(fib.u16(0) == 0xa5ec && fib.u16(2) >= 0xc1)
        val flags = fib.u16(10)
        if (flags and 0x8100 != 0) throw ImportError(ENCRYPTED)
        val length = fib.getInt(76) // FibRgLw97.ccpText excludes headers and notes.
        if (length > MAX_CHARS) throw ImportError(TOO_LONG)
        require(length >= 0)
        val table = file.stream(if (flags and 0x200 != 0) "1Table" else "0Table").littleEndian()
        val offset = fib.getInt(418) // FibRgFcLcb97.fcClx
        val size = fib.getInt(422)
        require(size > 0 && offset in 0..table.limit() - size)
        table.limit(offset + size)
        table.position(offset)
        while (table.get(table.position()).toInt() == 1) {
            table.get()
            val skip = table.short.toInt() and 0xffff
            table.position(table.position() + skip)
        }
        require(table.get().toInt() == 2)
        val n = table.int
        require(n in 4..table.remaining() && (n - 4) % 12 == 0)
        val pieces = (n - 4) / 12
        val cp = table.position()
        val descriptors = cp + 4 * (pieces + 1)
        val ansi = Charset.forName("windows-1252")
        val out = StringBuilder(length)
        var covered = 0
        for (i in 0 until pieces) {
            if (covered >= length) break
            val start = table.getInt(cp + 4*i)
            val end = minOf(length, table.getInt(cp + 4*(i+1)))
            require(start == covered && end >= start)
            val fc = table.getInt(descriptors + 8*i + 2)
            val compressed = fc and 0x40000000 != 0
            val pos = (fc and 0x3fffffff) / if (compressed) 2 else 1
            val count = (end - start) * if (compressed) 1 else 2
            require(pos <= data.size - count)
            out.append(String(data, pos, count, if (compressed) ansi else Charsets.UTF_16LE))
            covered = end
        }
        require(covered == length)
        return visibleText(out)
    }

    private fun visibleText(raw: CharSequence) = buildString {
        // Preserve field results (such as link labels), omit instructions.
        val fields = ArrayList<Boolean>()
        var hidden = 0
        for (c in raw) when (c) {
            '\u0013' -> { fields.add(true); hidden++ }
            '\u0014' -> if (fields.lastOrNull() == true) { fields[fields.lastIndex] = false; hidden-- }
            '\u0015' -> if (fields.isNotEmpty() && fields.removeAt(fields.lastIndex)) hidden--
            else -> if (hidden == 0) when (c) {
                '\r', '\n', '\u000b', '\u000c', '\u0007' -> append('\n')
                '\u001e' -> append('-')
                '\t' -> append(c)
                else -> if (!c.isISOControl()) append(c)
            }
        }
    }
}

private fun ByteArray.littleEndian() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
private fun ByteBuffer.u16(i: Int) = getShort(i).toInt() and 0xffff

// Read-only MS-CFB reader. Follow allocation chains with explicit size and
// cycle checks, including mini streams for short Word documents.
private class CompoundFile(private val bytes: ByteArray) {
    private val buf = bytes.littleEndian()
    private val block = when (buf.u16(30)) { 9 -> 512; 12 -> 4096; else -> error("sector") }
    private val sectors = bytes.size / block - 1
    private val fat = IntArray(sectors)
    private data class Entry(val first: Int, val size: Int)
    private val entries = mutableMapOf<String, Entry>()
    private fun address(id: Int): Int {
        require(id in 0 until sectors)
        return (id + 1) * block
    }
    init {
        require(buf.u16(32) == 6 && buf.getInt(56) == 4096)
        val fatCount = buf.getInt(44)
        require(fatCount in 1..sectors)
        val ids = ArrayList<Int>()
        for (i in 0 until minOf(fatCount,109)) ids.add(buf.getInt(76+4*i))
        var extra = buf.getInt(68)
        val visited = HashSet<Int>()
        while (ids.size < fatCount) {
            require(visited.add(extra))
            val at = address(extra)
            for (i in 0 until block/4-1) {
                if (ids.size == fatCount) break
                ids.add(buf.getInt(at+4*i))
            }
            extra = buf.getInt(at+block-4)
        }
        require(fatCount * (block/4) >= sectors)
        for (i in fat.indices) fat[i] = buf.getInt(address(ids[i/(block/4)]) + 4*(i%(block/4)))
        var sector = buf.getInt(48)
        visited.clear()
        while (sector != -2) {
            require(visited.add(sector))
            val base = address(sector)
            for (at in base until base+block step 128) {
                val kind = buf.get(at+66).toInt()
                if (kind != 2 && kind != 5) continue
                val len = buf.u16(at+64)
                if (len !in 2..64) continue
                val name = String(bytes,at,len-2,Charsets.UTF_16LE)
                if (name in listOf("WordDocument","0Table","1Table","EncryptedPackage","Root Entry")) {
                    entries.putIfAbsent(name, Entry(buf.getInt(at+116),buf.getInt(at+120)))
                }
            }
            sector = fat[sector]
        }
    }

    private fun read(entry: Entry, src: ByteArray = bytes, allocation: IntArray = fat, mini: Boolean = false): ByteArray {
        require(entry.size in 0..src.size)
        val unit = if (mini) 64 else block
        val result = ByteArray(entry.size)
        val visited = BooleanArray(allocation.size)
        var next = entry.first
        for (dest in result.indices step unit) {
            require(next in allocation.indices && !visited[next])
            visited[next] = true
            val pos = if (mini) next * unit else address(next)
            src.copyInto(result, dest, pos, pos + minOf(unit, result.size-dest))
            next = allocation[next]
        }
        return result
    }
    private val miniStream by lazy { read(entries.getValue("Root Entry")) }
    private val miniFat by lazy {
        val count = buf.getInt(64)
        require(count in 1..sectors)
        val map = read(Entry(buf.getInt(60),count*block)).littleEndian()
        IntArray(minOf(map.limit()/4, miniStream.size/64)) { map.getInt(it*4) }
    }
    fun contains(name:String) = entries.containsKey(name)
    fun stream(name:String): ByteArray {
        val entry = entries.getValue(name)
        return if (entry.size >= 4096) read(entry) else read(entry,miniStream,miniFat,true)
    }
}
