package org.virtuslab.yaml.internal.dump.serialize

import org.virtuslab.yaml.Node
import org.virtuslab.yaml.PrintSettings
import org.virtuslab.yaml.internal.load.parse.EventKind

trait Serializer {
  def toEvents(node: Node): Seq[EventKind] = toEvents(node, PrintSettings.default)
  def toEvents(node: Node, settings: PrintSettings): Seq[EventKind]
}
