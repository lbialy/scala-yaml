// Ported from kubuszok/kindlings: yaml-derivation/src/main/scala/hearth/kindlings/yamlderivation/internal/compiletime/rules/DecoderUseCachedDefWhenAvailableRule.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
// Modified for scala-yaml: package names, Scala 3.3 / released-API adjustments.
package org.virtuslab.yaml.internal.derivation.compiletime
package rules

import hearth.MacroCommons
import hearth.fp.effect.*
import hearth.std.*

import org.virtuslab.yaml.YamlConfig
import org.virtuslab.yaml.{ConstructError, Node}

trait DecoderUseCachedDefWhenAvailableRuleImpl {
  this: DecoderMacrosImpl & MacroCommons & StdExtensions & AnnotationSupport =>

  object DecoderUseCachedDefWhenAvailableRule
      extends DecoderDerivationRule("use cached def when available") {

    def apply[A: DecoderCtx]: MIO[Rule.Applicability[Expr[Either[ConstructError, A]]]] =
      Log.info(s"Attempting to use cached decoder for ${Type[A].prettyPrint}") >>
        dctx.getInstance[A].flatMap {
          case Some(instance) => callCachedInstance[A](instance)
          case None =>
            dctx.getHelper[A].flatMap {
              case Some(helperCall) => callCachedHelper[A](helperCall)
              case None             => yieldUnsupported[A]
            }
        }

    private def callCachedInstance[A: DecoderCtx](
        instance: Expr[org.virtuslab.yaml.YamlDecoder[A]]
    ): MIO[Rule.Applicability[Expr[Either[ConstructError, A]]]] =
      Log.info(s"Found cached decoder instance for ${Type[A].prettyPrint}") >> MIO.pure(
        Rule.matched(Expr.quote {
          Expr
            .splice(instance)
            .construct(Expr.splice(dctx.node))(org.virtuslab.yaml.LoadSettings.empty)
        })
      )

    private def callCachedHelper[A: DecoderCtx](
        helperCall: (Expr[Node], Expr[YamlConfig]) => Expr[Either[ConstructError, A]]
    ): MIO[Rule.Applicability[Expr[Either[ConstructError, A]]]] =
      Log.info(s"Found cached decoder helper for ${Type[A].prettyPrint}") >> MIO.pure(
        Rule.matched(helperCall(dctx.node, dctx.config))
      )

    private def yieldUnsupported[A: DecoderCtx]
        : MIO[Rule.Applicability[Expr[Either[ConstructError, A]]]] =
      MIO.pure(Rule.yielded(s"The type ${Type[A].prettyPrint} does not have a cached decoder"))
  }
}
