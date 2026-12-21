package org.virtuslab.yaml

/**
 * Runs the vendored yaml-test-suite (integration-tests/yaml-test-suite) and writes
 * integration-tests/target/yaml-suite-results.json.
 *
 * The spec fails when a case listed in loop/ratchet.txt stops passing. Cases that newly pass are
 * printed. `-Dyaml-suite.ratchet=update` adds them to the ratchet file; it never removes an id.
 *
 * loop/groups.tsv assigns failing cases to groups (see PARSER.md). The spec prints the pass count
 * per group. `-Dyaml-suite.group=E2` (or `E1,E2`) also prints every case of those groups with its
 * status, the first difference and the path of its input. Groups never change pass or fail.
 */
class OfficialTestSuiteSpec extends munit.FunSuite {

  private val repoRoot: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .take(os.pwd.segmentCount + 1)
      .find(p => os.exists(p / "integration-tests" / "yaml-test-suite" / "VERSION"))
      .getOrElse(sys.error(s"integration-tests/yaml-test-suite not found above ${os.pwd}"))

  private val suiteRoot   = repoRoot / "integration-tests" / "yaml-test-suite"
  private val resultsFile = repoRoot / "integration-tests" / "target" / "yaml-suite-results.json"
  private val ratchetFile = repoRoot / "loop" / "ratchet.txt"
  private val groupsFile  = repoRoot / "loop" / "groups.tsv"

  /** (case id, group) in file order; the order of first appearance is the groups' priority order. */
  private def readGroups(): List[(String, String)] =
    if (!os.exists(groupsFile)) Nil
    else
      os.read
        .lines(groupsFile)
        .map(_.trim)
        .filter(l => l.nonEmpty && !l.startsWith("#"))
        .map { line =>
          line.split('\t').toList match {
            case id :: group :: Nil => id.trim -> group.trim
            case _ => sys.error(s"$groupsFile: expected <id><TAB><group>, got: $line")
          }
        }
        .toList

  test("yaml-test-suite ratchet") {
    val cases   = YamlSuiteCase.loadAll(suiteRoot)
    val results = YamlSuiteRunner.runAll(cases).sortBy(_.testCase.id)

    os.write.over(resultsFile, YamlSuiteRunner.toJson(results), createFolders = true)

    val passing = results.filter(_.status == YamlSuiteStatus.Pass).map(_.testCase.id).toSet
    val ratchet =
      if (os.exists(ratchetFile)) os.read.lines(ratchetFile).map(_.trim).filter(_.nonEmpty).toSet
      else Set.empty[String]

    val counts = YamlSuiteStatus.all.map(s => s"${s.name}: ${results.count(_.status == s)}")
    println(s"yaml-test-suite: ${results.size} cases, ${counts.mkString(", ")}")
    println(s"results: $resultsFile")

    val unknown = ratchet -- cases.map(_.id)
    assert(
      unknown.isEmpty,
      s"ids in $ratchetFile that are not suite cases: ${sorted(unknown).mkString(" ")}"
    )

    val groups      = readGroups()
    val groupOf     = groups.toMap
    val groupOrder  = groups.map(_._2).distinct
    val unknownInGr = groups.map(_._1).toSet -- cases.map(_.id)
    assert(
      unknownInGr.isEmpty,
      s"ids in $groupsFile that are not suite cases: ${sorted(unknownInGr).mkString(" ")}"
    )
    val dupInGr = groups.groupBy(_._1).collect { case (id, gs) if gs.size > 1 => id }.toSet
    assert(
      dupInGr.isEmpty,
      s"ids listed more than once in $groupsFile: ${sorted(dupInGr).mkString(" ")}"
    )
    if (groups.nonEmpty) {
      println("groups (passing / listed):")
      groupOrder.foreach { g =>
        val inGroup = results.filter(r => groupOf.get(r.testCase.id).contains(g))
        println(
          f"  $g%-3s ${inGroup.count(_.status == YamlSuiteStatus.Pass)}%3d / ${inGroup.size}%3d"
        )
      }
      val ungrouped =
        results.filter(r => r.status != YamlSuiteStatus.Pass && !groupOf.contains(r.testCase.id))
      if (ungrouped.nonEmpty)
        println(
          s"failing cases with no group: ${sorted(ungrouped.map(_.testCase.id).toSet).mkString(" ")}"
        )
    }
    sys.props
      .get("yaml-suite.group")
      .map(_.split(',').map(_.trim).filter(_.nonEmpty).toList)
      .foreach { wanted =>
        val missing = wanted.filterNot(groupOrder.contains)
        assert(
          missing.isEmpty,
          s"unknown groups: ${missing.mkString(" ")} (known: ${groupOrder.mkString(" ")})"
        )
        wanted.foreach { g =>
          println(s"group $g:")
          results.filter(r => groupOf.get(r.testCase.id).contains(g)).foreach { r =>
            val detail = if (r.detail.isEmpty) "" else s": ${r.detail}"
            println(s"  ${r.testCase.id} ${r.status.name}$detail")
            println(
              s"    ${(suiteRoot / os.RelPath(r.testCase.id) / "in.yaml").relativeTo(repoRoot)}  (${r.testCase.name})"
            )
          }
        }
      }

    val newlyPassing = passing -- ratchet
    if (newlyPassing.nonEmpty) {
      println(s"newly passing (not in ratchet): ${sorted(newlyPassing).mkString(" ")}")
      if (sys.props.get("yaml-suite.ratchet").contains("update")) {
        os.write.over(
          ratchetFile,
          sorted(ratchet ++ newlyPassing).mkString("", "\n", "\n"),
          createFolders = true
        )
        println(s"added ${newlyPassing.size} ids to $ratchetFile")
      }
    }

    val regressed = results.filter(r => ratchet(r.testCase.id) && r.status != YamlSuiteStatus.Pass)
    val report =
      regressed.map(r => s"  ${r.testCase.id} ${r.status.name}: ${r.detail}").mkString("\n")
    assert(regressed.isEmpty, s"${regressed.size} ratcheted cases stopped passing:\n$report")
  }

  /** LC_ALL=C order: compare UTF-16 code units, which matches bytes for these ASCII ids. */
  private def sorted(ids: Set[String]): List[String] = ids.toList.sorted
}
