package org.virtuslab.yaml.internal.derivation.compiletime

import hearth.MacroCommons

import org.virtuslab.yaml.YamlConfig

/** The configuration of a derivation: the [[YamlConfig]] in implicit scope at the call site, [[YamlConfig.default]]
  * (scala-yaml's own behaviour) when there is none.
  */
trait ConfigSummoning { this: MacroCommons =>

  def summonConfig: Expr[YamlConfig] = {
    implicit val ConfigT: Type[YamlConfig] = Type.of[YamlConfig]
    Expr.summonImplicit[YamlConfig].toOption.getOrElse(Expr.quote(YamlConfig.default))
  }
}
