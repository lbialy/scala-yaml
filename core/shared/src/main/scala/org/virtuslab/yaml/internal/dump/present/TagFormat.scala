package org.virtuslab.yaml.internal.dump.present

import java.nio.charset.StandardCharsets

/**
 * Writes a tag in the shortest form that reads back as the same tag, in a document without
 * `%TAG` directives: `!!name` for `tag:yaml.org,2002:name`, `!name` for a local tag, `!<uri>` for
 * any other URI, and the non-specific `!` as it is.
 */
private[yaml] object TagFormat {
  private final val CorePrefix = "tag:yaml.org,2002:"

  def format(tag: String): String =
    if (tag == "!") tag
    else if (tag.startsWith(CorePrefix) && tag.length > CorePrefix.length)
      "!!" + suffix(tag.substring(CorePrefix.length))
    else if (tag.startsWith("!")) "!" + suffix(tag.substring(1))
    else verbatim(tag)

  // ns-tag-char: a character of a URI except `!` and the flow indicators
  private def isTagChar(c: Char): Boolean =
    c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' ||
      "-#;/?:@&=+$_.~*'()".indexOf(c.toInt) >= 0

  // anything else is percent-encoded, which the parser decodes in a shorthand
  private def suffix(s: String): String = encode(s, isTagChar)

  // A verbatim tag is read as it is, so what can stand in one is not encoded; white space, `>` and
  // non-printable characters cannot, and only their encoded form can be written.
  private def verbatim(s: String): String =
    "!<" + encode(
      s,
      c => c > ' ' && c != '>' && c != '\u007f' && !(c >= '\u0080' && c < '\u00a0')
    ) +
      ">"

  private def encode(s: String, allowed: Char => Boolean): String =
    if (s.forall(allowed)) s
    else {
      val sb = new java.lang.StringBuilder
      var i  = 0
      while (i < s.length) {
        val c = s.charAt(i)
        if (allowed(c)) {
          sb.append(c)
          i += 1
        } else {
          val n = Character.charCount(s.codePointAt(i))
          s.substring(i, i + n).getBytes(StandardCharsets.UTF_8).foreach { b =>
            sb.append('%')
              .append(Character.toUpperCase(Character.forDigit((b >> 4) & 0xf, 16)))
              .append(Character.toUpperCase(Character.forDigit(b & 0xf, 16)))
          }
          i += n
        }
      }
      sb.toString
    }
}
