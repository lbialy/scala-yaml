package org.virtuslab.yaml

import scala.deriving.Mirror

private[yaml] trait YamlCodecCompanionCrossCompat {

  def make[A](implicit decoder: YamlDecoder[A], encoder: YamlEncoder[A]): YamlCodec[A]

  inline def derived[T](using m: Mirror.Of[T]): YamlCodec[T] =
    val decoder = YamlDecoder.derived[T]
    val encoder = YamlEncoder.derived[T]
    make(decoder, encoder)

  /** Derives a codec for any supported type (also those without a `Mirror`), with the [[YamlConfig]] in implicit scope. */
  inline def derive[T](using config: YamlConfig): YamlCodec[T] =
    val decoder = YamlDecoder.derive[T]
    val encoder = YamlEncoder.derive[T]
    make(decoder, encoder)
}
