package org.virtuslab.yaml.internal.load.reader.token

/** Chomping controls how final line breaks and trailing empty lines are interpreted. YAML provides
  * three chomping methods:
  *
  * 1. Strip - stripping is specified by the “-” chomping indicator. In this case, the final line
  * break and any trailing empty lines are excluded from the scalar’s content.
  *
  * 2. Clip - clipping is the default behavior used if no explicit chomping indicator is specified.
  * In this case, the final line break character is preserved in the scalar’s content. However, any
  * trailing empty lines are excluded from the scalar’s content.
  *
  * 3. Keep - keeping is specified by the “+” chomping indicator. In this case, the final line break
  * and any trailing empty lines are considered to be part of the scalar’s content. These additional
  * lines are not subject to folding.
  */
sealed abstract class BlockChompingIndicator(indicator: Char)

case object BlockChompingIndicator {

  /** Final break and any trailing empty lines are part of the content. */
  case object Keep extends BlockChompingIndicator('+')

  /** The final break and any trailing empty lines are not part of the content. */
  case object Strip extends BlockChompingIndicator('-')

  /** The final break is part of the content, the trailing empty lines are not. The default. */
  case object Clip extends BlockChompingIndicator(' ')
}
