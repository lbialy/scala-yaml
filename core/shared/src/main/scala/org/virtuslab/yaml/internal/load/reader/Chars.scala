package org.virtuslab.yaml.internal.load.reader

/**
  * YAML 1.2.2 character classes, named after the productions of the spec
  * (https://yaml.org/spec/1.2.2/#51-character-set and following).
  *
  * Characters are passed as `Int` so that [[Chars.EOF]] (`-1`) can never collide with a real
  * character of the input.
  */
private[yaml] object Chars {

  /** End of input. Not a character: a `String` can hold every `Char` value. */
  final val EOF = -1

  /** s-white ::= s-space | s-tab */
  def isWhite(c: Int): Boolean = c == ' ' || c == '\t'

  /** b-char ::= b-line-feed | b-carriage-return. Lone CR is a line break in YAML 1.2. */
  def isBreak(c: Int): Boolean = c == '\n' || c == '\r'

  /** s-white | b-char | end of input: what may follow an indicator such as `-`, `?` or `:`. */
  def isBlankOrEnd(c: Int): Boolean = c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == EOF

  /** ns-char ::= nb-char - s-white (also not end of input) */
  def isNsChar(c: Int): Boolean = c != EOF && !isBlankOrEnd(c)

  /**
    * c-printable. Surrogate code units are accepted: the input is a UTF-16 `String` and a pair
    * stands for a code point from U+10000, which is printable.
    */
  def isPrintable(c: Int): Boolean =
    c == 0x09 || c == 0x0a || c == 0x0d ||
      (c >= 0x20 && c <= 0x7e) || c == 0x85 ||
      (c >= 0xa0 && c <= 0xfffd)

  /** c-flow-indicator ::= `,` | `[` | `]` | `{` | `}` */
  def isFlowIndicator(c: Int): Boolean =
    c == ',' || c == '[' || c == ']' || c == '{' || c == '}'

  /** c-indicator, the characters that have a meaning of their own at the start of a node. */
  def isIndicator(c: Int): Boolean =
    c match {
      case '-' | '?' | ':' | ',' | '[' | ']' | '{' | '}' | '#' | '&' | '*' | '!' | '|' | '>' |
          '\'' | '"' | '%' | '@' | '`' =>
        true
      case _ => false
    }

  /** ns-anchor-char ::= ns-char - c-flow-indicator */
  def isNsAnchorChar(c: Int): Boolean = isNsChar(c) && !isFlowIndicator(c)

  /** ns-plain-safe(c): in a flow collection the flow indicators are excluded. */
  def isNsPlainSafe(c: Int, inFlow: Boolean): Boolean =
    isNsChar(c) && !(inFlow && isFlowIndicator(c))
}
