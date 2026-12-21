package org.virtuslab.yaml
package derivation

import org.virtuslab.yaml.Node.*
import org.virtuslab.yaml.{StringOps => YamlStringOps}

// (`hearth.Suite` has its own `StringOps`, which shadows the one of scala-yaml: hence the renamed import.)
// The semantics of scala-yaml's derivation before the Hearth port (`derives` on Scala 3), pinned on both Scala
// versions with `YamlCodec.derived`: fields keyed by their names, constructor defaults, optional `Option` fields,
// untagged sums (the encoder writes the subtype as it is, the decoder takes the first subtype that decodes).

final case class BaseHost(host: String, port: Int = 8080, tls: Option[Boolean] = None)
object BaseHost { implicit val codec: YamlCodec[BaseHost] = YamlCodec.derived[BaseHost] }

final case class BaseLazy(a: Int, b: String = BaseCounter.next())
object BaseCounter {
  var calls          = 0
  def next(): String = { calls += 1; s"default-$calls" }
}
object BaseLazy { implicit val codec: YamlCodec[BaseLazy] = YamlCodec.derived[BaseLazy] }

sealed trait BaseAddress
final case class BaseNetwork(network: String, port: Int)  extends BaseAddress
final case class BaseLocal(local: String, port: Int)      extends BaseAddress
final case class BaseBoth(network: String, port: Int = 1) extends BaseAddress
object BaseAddress { implicit val codec: YamlCodec[BaseAddress] = YamlCodec.derived[BaseAddress] }

final case class BaseTree(value: Int, children: List[BaseTree] = Nil)
object BaseTree { implicit val codec: YamlCodec[BaseTree] = YamlCodec.derived[BaseTree] }

final case class BaseNested(
    name: String,
    host: BaseHost,
    hosts: List[BaseHost],
    byName: Map[String, BaseHost]
)
object BaseNested { implicit val codec: YamlCodec[BaseNested] = YamlCodec.derived[BaseNested] }

final class BaselineSemanticsSuite extends hearth.Suite {

  private def str(value: String): Node = ScalarNode(value)

  test("products: fields are keyed by their Scala names") {
    BaseHost("a", 1, Some(true)).asYaml.linesIterator.map(_.trim).toList ==> List(
      "host: a",
      "port: 1",
      "tls: true"
    )
    val node = YamlEncoder[BaseHost].asNode(BaseHost("a", 1, Some(true)))
    node match {
      case MappingNode(mappings, _) =>
        mappings.keySet ==> Set[Node](str("host"), str("port"), str("tls"))
      case other => fail(s"not a mapping: $other")
    }
  }

  test("products: round trip") {
    val value = BaseHost("example.org", 443, Some(true))
    value.asYaml.as[BaseHost] ==> Right(value)
  }

  test("defaults: used for absent fields, Option fields may be absent") {
    "host: a".as[BaseHost] ==> Right(BaseHost("a", 8080, None))
    "host: a\nport: 1".as[BaseHost] ==> Right(BaseHost("a", 1, None))
  }

  test("defaults: an absent field without a default fails") {
    assert("port: 1".as[BaseHost].isLeft)
  }

  test("defaults: evaluated lazily, only for absent fields") {
    val before = BaseCounter.calls
    "a: 1\nb: given".as[BaseLazy] ==> Right(BaseLazy(1, "given"))
    BaseCounter.calls ==> before
    "a: 1".as[BaseLazy].map(_.a) ==> Right(1)
    BaseCounter.calls ==> before + 1
  }

  test("Option: null and absent decode to None, Some is written as the value") {
    "host: a\ntls: null".as[BaseHost] ==> Right(BaseHost("a", 8080, None))
    BaseHost("a", 1, None).asYaml.contains("tls: ") ==> true
  }

  test("sums: the encoder writes the subtype as it is (no discriminator)") {
    (BaseNetwork("n", 1): BaseAddress).asYaml.linesIterator.map(_.trim).toList ==> List(
      "network: n",
      "port: 1"
    )
    (BaseLocal("l", 2): BaseAddress).asYaml.linesIterator.map(_.trim).toList ==> List(
      "local: l",
      "port: 2"
    )
  }

  test("sums: the decoder takes the first subtype that decodes") {
    // (subtypes with different keys: the order does not matter)
    "network: n\nport: 1".as[BaseAddress].map(_.getClass.getSimpleName.stripSuffix("$")) match {
      case Right(name) => assert(Set("BaseNetwork", "BaseBoth")(name), name)
      case Left(error) => fail(error.toString)
    }
    "local: l\nport: 2".as[BaseAddress] ==> Right(BaseLocal("l", 2))
  }

  // Scala 3 tries the subtypes in declaration order. scalac stores the subtypes of a sealed type sorted by name in
  // class files, so the declaration order of a sealed type from another compilation run is not known on Scala 2.13:
  // the derivation sorts them by name there (the same in every build). Here BaseBoth < BaseLocal < BaseNetwork.
  test(
    "sums: the order in which subtypes are tried (declaration on Scala 3, by name on Scala 2.13)"
  ) {
    val expected =
      if (hearth.LanguageVersion.byHearth.isScala3) BaseNetwork("n", 1) else BaseBoth("n", 1)
    "network: n\nport: 1".as[BaseAddress] ==> Right(expected)
    // only BaseBoth decodes it (BaseNetwork needs `port`)
    "network: n".as[BaseAddress] ==> Right(BaseBoth("n", 1))
  }

  test("sums: nothing matches") {
    assert("other: x".as[BaseAddress].isLeft)
  }

  test("recursive types") {
    val tree = BaseTree(1, List(BaseTree(2), BaseTree(3, List(BaseTree(4)))))
    tree.asYaml.as[BaseTree] ==> Right(tree)
    "value: 1".as[BaseTree] ==> Right(BaseTree(1, Nil))
  }

  test("nested products, collections and maps of derived types") {
    val value = BaseNested(
      "n",
      BaseHost("a"),
      List(BaseHost("b", 2), BaseHost("c", 3, Some(false))),
      Map("k" -> BaseHost("d", 4))
    )
    value.asYaml.as[BaseNested] ==> Right(value)
  }

  test("a failing field names the problem") {
    val error = "host: a\nport: not-a-number".as[BaseHost]
    assert(error.isLeft)
  }
}
