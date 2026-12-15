package cn.a10miaomiao.bilimiao.danmaku.platform

/**
 * iOS 端轻量级 B站弹幕 XML 解析器（纯 Kotlin 实现，避免 Objective-C Delegate 桥接开销）。
 * 支持标准标签、属性解析、XML 实体反转义、注释与 CDATA 跳过。
 */
actual fun parseBiliDanmakuXml(
    input: ByteArray,
    onElementStart: (uri: String?, localName: String, qName: String?, attributes: Map<String, String>) -> Unit,
    onElementEnd: (uri: String?, localName: String, qName: String?) -> Unit,
    onCharacters: (text: String) -> Unit,
) {
    val xml = input.decodeToString()
    val len = xml.length
    var i = 0

    while (i < len) {
        val lt = xml.indexOf('<', i)
        if (lt == -1) {
            if (i < len) {
                onCharacters(unescapeXml(xml.substring(i)))
            }
            break
        }
        if (lt > i) {
            onCharacters(unescapeXml(xml.substring(i, lt)))
        }

        // 处理注释 <!-- ... -->
        if (xml.startsWith("<!--", lt)) {
            val end = xml.indexOf("-->", lt + 4)
            i = if (end == -1) len else end + 3
            continue
        }
        // 处理 CDATA <![CDATA[ ... ]]>
        if (xml.startsWith("<![CDATA[", lt)) {
            val end = xml.indexOf("]]>", lt + 9)
            if (end == -1) {
                onCharacters(xml.substring(lt + 9))
                break
            } else {
                onCharacters(xml.substring(lt + 9, end))
                i = end + 3
                continue
            }
        }
        // 处理声明 <?xml ... ?> 或 <!DOCTYPE ...>
        if (lt + 1 < len && (xml[lt + 1] == '?' || xml[lt + 1] == '!')) {
            val end = xml.indexOf('>', lt + 2)
            i = if (end == -1) len else end + 1
            continue
        }

        val gt = findTagEnd(xml, lt + 1)
        if (gt == -1) break

        val tagContent = xml.substring(lt + 1, gt).trim()
        if (tagContent.startsWith("/")) {
            val name = tagContent.substring(1).trim()
            val localName = name.substringAfter(':', name)
            onElementEnd(null, localName, name)
        } else if (tagContent.isNotEmpty()) {
            val selfClosing = tagContent.endsWith("/")
            val body = if (selfClosing) tagContent.dropLast(1).trimEnd() else tagContent
            val (qName, attrs) = parseStartTag(body)
            val localName = qName.substringAfter(':', qName)
            onElementStart(null, localName, qName, attrs)
            if (selfClosing) {
                onElementEnd(null, localName, qName)
            }
        }
        i = gt + 1
    }
}

private fun findTagEnd(xml: String, start: Int): Int {
    var quote: Char = '\u0000'
    for (idx in start until xml.length) {
        val c = xml[idx]
        if (quote != '\u0000') {
            if (c == quote) quote = '\u0000'
        } else {
            when (c) {
                '"', '\'' -> quote = c
                '>' -> return idx
            }
        }
    }
    return -1
}

private fun parseStartTag(body: String): Pair<String, Map<String, String>> {
    val len = body.length
    var idx = 0
    while (idx < len && !body[idx].isWhitespace()) idx++
    val name = body.substring(0, idx)
    val attrs = mutableMapOf<String, String>()

    while (idx < len) {
        while (idx < len && body[idx].isWhitespace()) idx++
        if (idx >= len) break
        val keyStart = idx
        while (idx < len && body[idx] != '=' && !body[idx].isWhitespace()) idx++
        val key = body.substring(keyStart, idx)
        while (idx < len && body[idx].isWhitespace()) idx++
        if (idx >= len || body[idx] != '=') continue
        idx++ // skip '='
        while (idx < len && body[idx].isWhitespace()) idx++
        if (idx >= len) break
        val quote = body[idx]
        if (quote == '"' || quote == '\'') {
            idx++
            val valStart = idx
            while (idx < len && body[idx] != quote) idx++
            val value = unescapeXml(body.substring(valStart, idx))
            if (idx < len) idx++
            attrs[key.substringAfter(':', key)] = value
        } else {
            val valStart = idx
            while (idx < len && !body[idx].isWhitespace()) idx++
            attrs[key.substringAfter(':', key)] = unescapeXml(body.substring(valStart, idx))
        }
    }
    return name to attrs
}

private fun unescapeXml(text: String): String {
    if (!text.contains('&')) return text
    val sb = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c == '&') {
            val semi = text.indexOf(';', i + 1)
            if (semi != -1 && semi - i <= 10) {
                val entity = text.substring(i + 1, semi)
                val decoded = when {
                    entity == "amp" -> "&"
                    entity == "lt" -> "<"
                    entity == "gt" -> ">"
                    entity == "quot" -> "\""
                    entity == "apos" -> "'"
                    entity.startsWith("#x") || entity.startsWith("#X") -> {
                        entity.substring(2).toIntOrNull(16)?.let { codePointToString(it) }
                    }
                    entity.startsWith("#") -> {
                        entity.substring(1).toIntOrNull(10)?.let { codePointToString(it) }
                    }
                    else -> null
                }
                if (decoded != null) {
                    sb.append(decoded)
                    i = semi + 1
                    continue
                }
            }
        }
        sb.append(c)
        i++
    }
    return sb.toString()
}

private fun codePointToString(cp: Int): String {
    if (cp in 0..0xFFFF) return cp.toChar().toString()
    if (cp in 0x10000..0x10FFFF) {
        val offset = cp - 0x10000
        val high = (0xD800 + (offset ushr 10)).toChar()
        val low = (0xDC00 + (offset and 0x3FF)).toChar()
        return "$high$low"
    }
    return ""
}
