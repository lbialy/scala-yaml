package org.virtuslab.yaml.internal.load.reader

import org.virtuslab.yaml.Range
import org.virtuslab.yaml.ScannerError
import org.virtuslab.yaml.internal.load.reader.token.TokenKind
import org.virtuslab.yaml.internal.load.reader.token.TokenKind._

private[reader] final class TokenizerContext(reader: Reader) {

  /** Tokens scanned and not yet handed to the parser. */
  val tokens = new TokenQueue(reader)

  /** How many tokens were handed to the parser: `tokensParsed + i` numbers `tokens(i)`. */
  var tokensParsed = 0

  /**
    * A simple key (an implicit mapping key) may start here: true at a line start and after `-`,
    * `,`, `[` and `{`; false after a scalar, an anchor, a tag, an alias and `:`.
    */
  var allowSimpleKey: Boolean = true

  /** How many tokens were scanned so far. */
  def tokensScanned: Int = tokensParsed + tokens.length

  /**
    * `tokensScanned` right after the last quoted scalar or flow collection end. When no other token
    * came since, a `:` in a flow collection is a value indicator whatever follows it, and
    * whatever separates the two (`{"a":1}`, YAML 1.2.2, 7.4.2).
    */
  var jsonLikeTokens: Int = -1

  def afterJsonLike: Boolean = jsonLikeTokens == tokensScanned

  /** A simple key may start here. */
  def allowKeys(): Unit = allowSimpleKey = true

  private[this] var indentations      = new Array[Int](8)
  private[this] var indentationSize   = 0
  private[this] var flowSequenceLevel = 0
  private[this] var flowMappingLevel  = 0

  def hasNoIndent: Boolean = indentationSize == 0 || indentations(indentationSize - 1) == 0
  def indent: Int          = if (indentationSize == 0) -1 else indentations(indentationSize - 1)
  def addIndent(newIndent: Int): Unit = {
    val i = indentationSize
    if (i == indentations.length) indentations = java.util.Arrays.copyOf(indentations, i << 1)
    indentations(i) = newIndent
    indentationSize += 1
  }
  def removeLastIndent(): Unit = if (indentationSize > 0) indentationSize -= 1

  // Simple key table. Slot 0 is the block context, every open flow collection adds one slot.
  // A slot holds at most one candidate: the first token of a possible implicit key. It is
  // identified by its token number, so a token can be inserted in front of it when the `:`
  // arrives, however many tokens (anchor, tag, ...) the key has.
  private[this] var keyLevel       = 0
  private[this] var keyPossible    = new Array[Boolean](8)
  private[this] var keyRequired    = new Array[Boolean](8)
  private[this] var keyTokenNumber = new Array[Int](8)
  private[this] var keyOffset      = new Array[Int](8)
  private[this] var keyLine        = new Array[Int](8)
  private[this] var keyColumn      = new Array[Int](8)
  // the level belongs to a flow sequence, where an implicit key is on one line (YAML 1.2.2, 7.4.1)
  private[this] var keyInSequence = new Array[Boolean](8)
  // a `?` started the current entry of the flow collection of the level: what follows is its key,
  // not a candidate for an implicit one
  private[this] var keyExplicit = new Array[Boolean](8)

  /** A simple key must not be longer than this many characters (YAML 1.2.2, 7.4.2). */
  private final val MaxSimpleKeyLength = 1024

  /**
    * Saves the token that is about to be appended to the queue (it has the number
    * `tokensParsed + tokens.length`) as the candidate for a simple key at the current level.
    * The token begins at the given position.
    */
  def saveSimpleKey(offset: Int, line: Int, column: Int): Unit = {
    removeSimpleKey()
    val l = keyLevel
    if (l == 0 || !keyExplicit(l)) {
      keyPossible(l) = true
      // a token at the indentation of its block mapping can only be a key
      keyRequired(l) = l == 0 && indent == column
      keyTokenNumber(l) = tokensParsed + tokens.length
      keyOffset(l) = offset
      keyLine(l) = line
      keyColumn(l) = column
    }
  }

  /** Whether a `?` started the current entry of the flow collection, and its `:` has not come. */
  def inExplicitFlowKey: Boolean                   = keyExplicit(keyLevel)
  def inExplicitFlowKey_=(explicit: Boolean): Unit = keyExplicit(keyLevel) = explicit

  /** Drops the candidate of the current level; an error when it had to be a key. */
  def removeSimpleKey(): Unit = {
    val l = keyLevel
    if (keyPossible(l)) {
      if (keyRequired(l)) {
        throw ScannerError.from(startOfKey(l), "Could not find expected ':' after a mapping key")
      }
      keyPossible(l) = false
    }
  }

  /**
    * A block-level candidate on an earlier line than the cursor, or more than 1024 characters
    * before it, can no longer become a key. Inside a flow mapping a key may span lines
    * (YAML 1.2.2, 7.4.2), so those candidates stay until a `:`, `,` or the closing bracket; inside
    * a flow sequence an implicit key is on one line and has at most 1024 characters.
    */
  def dropStaleSimpleKeys(): Unit = {
    val l = keyLevel
    if (l > 0 && keyInSequence(l) && keyPossible(l)) {
      if (keyLine(l) < reader.line || keyOffset(l) + MaxSimpleKeyLength < reader.offset) {
        keyPossible(l) = false
      }
    }
    if (keyPossible(0)) {
      if (keyLine(0) < reader.line || keyOffset(0) + MaxSimpleKeyLength < reader.offset) {
        if (keyRequired(0)) {
          throw ScannerError.from(startOfKey(0), "Could not find expected ':' after a mapping key")
        }
        keyPossible(0) = false
      }
    }
  }

  /** The cursor is not too far from a key that starts at `offset`, on the same line. */
  def mayBeSimpleKey(offset: Int): Boolean = offset + MaxSimpleKeyLength >= reader.offset

  /** Drops every candidate, at the end of the stream and at document boundaries. */
  def clearSimpleKeys(): Unit = {
    removeSimpleKey()
    var l = 0
    while (l <= keyLevel) {
      keyPossible(l) = false
      l += 1
    }
  }

  def hasSimpleKey: Boolean = keyPossible(keyLevel)

  private def startOfKey(level: Int): Range =
    reader.rangeAt(keyOffset(level), keyLine(level), keyColumn(level))

  /** Range (without an end) of the first token of the last candidate at the current level. */
  def simpleKeyStart: Range = startOfKey(keyLevel)
  def simpleKeyOffset: Int  = keyOffset(keyLevel)
  def simpleKeyLine: Int    = keyLine(keyLevel)
  def simpleKeyColumn: Int  = keyColumn(keyLevel)

  /** Position in `tokens` of the first token of the candidate at the current level. */
  def simpleKeyIndex: Int = keyTokenNumber(keyLevel) - tokensParsed

  /** Takes the candidate at the current level; the caller inserts the key token. */
  def takeSimpleKey(): Unit = keyPossible(keyLevel) = false

  /**
    * The parser may not see the head of the queue while it can still turn out to be the start of
    * a key: a `MappingKey` would have to be put in front of it. The candidates of deeper levels
    * come later in the queue, so the outermost one decides.
    */
  def needMoreTokens(): Boolean = {
    if (tokens.isEmpty) true
    else {
      var l = 0
      while (l <= keyLevel) {
        if (keyPossible(l)) return keyTokenNumber(l) == tokensParsed
        l += 1
      }
      false
    }
  }

  private def pushKeyLevel(): Unit = {
    keyLevel += 1
    if (keyLevel == keyPossible.length) {
      val n = keyLevel << 1
      keyPossible = java.util.Arrays.copyOf(keyPossible, n)
      keyRequired = java.util.Arrays.copyOf(keyRequired, n)
      keyTokenNumber = java.util.Arrays.copyOf(keyTokenNumber, n)
      keyOffset = java.util.Arrays.copyOf(keyOffset, n)
      keyLine = java.util.Arrays.copyOf(keyLine, n)
      keyColumn = java.util.Arrays.copyOf(keyColumn, n)
      keyInSequence = java.util.Arrays.copyOf(keyInSequence, n)
      keyExplicit = java.util.Arrays.copyOf(keyExplicit, n)
    }
    keyPossible(keyLevel) = false
    keyExplicit(keyLevel) = false
  }

  private def popKeyLevel(): Unit =
    if (keyLevel > 0) {
      keyPossible(keyLevel) = false
      keyLevel -= 1
    }

  /** Closes the block collections that are indented more than `current`. */
  def closeBlocks(current: Int): Unit =
    while (current < indent) {
      removeLastIndent()
      append(BlockEnd)
    }

  /** Appends a token at the cursor. */
  def append(kind: TokenKind): Unit =
    tokens.append(kind, reader.offset, reader.line, reader.column)

  def enterFlowSequence: Unit = {
    flowSequenceLevel += 1
    pushKeyLevel()
    keyInSequence(keyLevel) = true
  }
  def leaveFlowSequence: Unit = {
    flowSequenceLevel -= 1
    popKeyLevel()
  }

  def enterFlowMapping: Unit = {
    flowMappingLevel += 1
    pushKeyLevel()
    keyInSequence(keyLevel) = false
  }
  def leaveFlowMapping: Unit = {
    flowMappingLevel -= 1
    popKeyLevel()
  }

  def isAllowedSpecialCharacter(char: Int): Boolean =
    if ((char == ',' || char == '}') && flowMappingLevel > 0) false
    else if ((char == ',' || char == ']') && flowSequenceLevel > 0) false
    else true

  def isInFlowMapping: Boolean    = flowMappingLevel > 0
  def isInFlowSequence: Boolean   = flowSequenceLevel > 0
  def isInFlowCollection: Boolean = isInFlowMapping || isInFlowSequence

  def isInBlockCollection: Boolean = !isInFlowCollection

  /** Appends a `---` or `...`, which ends every block collection. */
  def appendDocumentMarker(kind: TokenKind): Unit = {
    clearSimpleKeys()
    closeBlocks(-1)
    append(kind)
  }
}
