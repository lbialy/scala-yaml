package org.virtuslab.yaml.internal.load.reader

/**
 * A comment or a blank line the scanner passed over (only when comments are kept).
 *
 *  - `offset`, `line`, `column`: where the `#` is (for a blank line, where its line break is);
 *  - `inline`: something other than white space precedes the `#` on its line;
 *  - `text`: what follows the `#` up to the end of the line; empty for a blank line.
 */
private[yaml] final class CommentRecord(
    val offset: Int,
    val line: Int,
    val column: Int,
    val blank: Boolean,
    val inline: Boolean,
    val text: String
)
