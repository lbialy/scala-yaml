// Ported from kubuszok/kindlings: yaml-derivation/src/test/scala/hearth/kindlings/yamlderivation/manyInstances409Examples.scala
// Copyright (c) the Kindlings authors (Mateusz Kubuszok and contributors), Apache License 2.0.
package org.virtuslab.yaml
package derivation

// Issue #409: a sealed trait of 257 subtypes (K1 = an empty case class, Oi = case objects), each with an instance of its own.
// Plain, mechanically generated source. The instances of the whole trait are derived in files of their own (the Scala 3
// typer's stack use grows with the number of subtypes, and the repository builds with -Xss4M).

sealed trait ManyInst409
object ManyInst409 {
  final case class K1() extends ManyInst409
  case object O1        extends ManyInst409
  case object O2        extends ManyInst409
  case object O3        extends ManyInst409
  case object O4        extends ManyInst409
  case object O5        extends ManyInst409
  case object O6        extends ManyInst409
  case object O7        extends ManyInst409
  case object O8        extends ManyInst409
  case object O9        extends ManyInst409
  case object O10       extends ManyInst409
  case object O11       extends ManyInst409
  case object O12       extends ManyInst409
  case object O13       extends ManyInst409
  case object O14       extends ManyInst409
  case object O15       extends ManyInst409
  case object O16       extends ManyInst409
  case object O17       extends ManyInst409
  case object O18       extends ManyInst409
  case object O19       extends ManyInst409
  case object O20       extends ManyInst409
  case object O21       extends ManyInst409
  case object O22       extends ManyInst409
  case object O23       extends ManyInst409
  case object O24       extends ManyInst409
  case object O25       extends ManyInst409
  case object O26       extends ManyInst409
  case object O27       extends ManyInst409
  case object O28       extends ManyInst409
  case object O29       extends ManyInst409
  case object O30       extends ManyInst409
  case object O31       extends ManyInst409
  case object O32       extends ManyInst409
  case object O33       extends ManyInst409
  case object O34       extends ManyInst409
  case object O35       extends ManyInst409
  case object O36       extends ManyInst409
  case object O37       extends ManyInst409
  case object O38       extends ManyInst409
  case object O39       extends ManyInst409
  case object O40       extends ManyInst409
  case object O41       extends ManyInst409
  case object O42       extends ManyInst409
  case object O43       extends ManyInst409
  case object O44       extends ManyInst409
  case object O45       extends ManyInst409
  case object O46       extends ManyInst409
  case object O47       extends ManyInst409
  case object O48       extends ManyInst409
  case object O49       extends ManyInst409
  case object O50       extends ManyInst409
  case object O51       extends ManyInst409
  case object O52       extends ManyInst409
  case object O53       extends ManyInst409
  case object O54       extends ManyInst409
  case object O55       extends ManyInst409
  case object O56       extends ManyInst409
  case object O57       extends ManyInst409
  case object O58       extends ManyInst409
  case object O59       extends ManyInst409
  case object O60       extends ManyInst409
  case object O61       extends ManyInst409
  case object O62       extends ManyInst409
  case object O63       extends ManyInst409
  case object O64       extends ManyInst409
  case object O65       extends ManyInst409
  case object O66       extends ManyInst409
  case object O67       extends ManyInst409
  case object O68       extends ManyInst409
  case object O69       extends ManyInst409
  case object O70       extends ManyInst409
  case object O71       extends ManyInst409
  case object O72       extends ManyInst409
  case object O73       extends ManyInst409
  case object O74       extends ManyInst409
  case object O75       extends ManyInst409
  case object O76       extends ManyInst409
  case object O77       extends ManyInst409
  case object O78       extends ManyInst409
  case object O79       extends ManyInst409
  case object O80       extends ManyInst409
  case object O81       extends ManyInst409
  case object O82       extends ManyInst409
  case object O83       extends ManyInst409
  case object O84       extends ManyInst409
  case object O85       extends ManyInst409
  case object O86       extends ManyInst409
  case object O87       extends ManyInst409
  case object O88       extends ManyInst409
  case object O89       extends ManyInst409
  case object O90       extends ManyInst409
  case object O91       extends ManyInst409
  case object O92       extends ManyInst409
  case object O93       extends ManyInst409
  case object O94       extends ManyInst409
  case object O95       extends ManyInst409
  case object O96       extends ManyInst409
  case object O97       extends ManyInst409
  case object O98       extends ManyInst409
  case object O99       extends ManyInst409
  case object O100      extends ManyInst409
  case object O101      extends ManyInst409
  case object O102      extends ManyInst409
  case object O103      extends ManyInst409
  case object O104      extends ManyInst409
  case object O105      extends ManyInst409
  case object O106      extends ManyInst409
  case object O107      extends ManyInst409
  case object O108      extends ManyInst409
  case object O109      extends ManyInst409
  case object O110      extends ManyInst409
  case object O111      extends ManyInst409
  case object O112      extends ManyInst409
  case object O113      extends ManyInst409
  case object O114      extends ManyInst409
  case object O115      extends ManyInst409
  case object O116      extends ManyInst409
  case object O117      extends ManyInst409
  case object O118      extends ManyInst409
  case object O119      extends ManyInst409
  case object O120      extends ManyInst409
  case object O121      extends ManyInst409
  case object O122      extends ManyInst409
  case object O123      extends ManyInst409
  case object O124      extends ManyInst409
  case object O125      extends ManyInst409
  case object O126      extends ManyInst409
  case object O127      extends ManyInst409
  case object O128      extends ManyInst409
  case object O129      extends ManyInst409
  case object O130      extends ManyInst409
  case object O131      extends ManyInst409
  case object O132      extends ManyInst409
  case object O133      extends ManyInst409
  case object O134      extends ManyInst409
  case object O135      extends ManyInst409
  case object O136      extends ManyInst409
  case object O137      extends ManyInst409
  case object O138      extends ManyInst409
  case object O139      extends ManyInst409
  case object O140      extends ManyInst409
  case object O141      extends ManyInst409
  case object O142      extends ManyInst409
  case object O143      extends ManyInst409
  case object O144      extends ManyInst409
  case object O145      extends ManyInst409
  case object O146      extends ManyInst409
  case object O147      extends ManyInst409
  case object O148      extends ManyInst409
  case object O149      extends ManyInst409
  case object O150      extends ManyInst409
  case object O151      extends ManyInst409
  case object O152      extends ManyInst409
  case object O153      extends ManyInst409
  case object O154      extends ManyInst409
  case object O155      extends ManyInst409
  case object O156      extends ManyInst409
  case object O157      extends ManyInst409
  case object O158      extends ManyInst409
  case object O159      extends ManyInst409
  case object O160      extends ManyInst409
  case object O161      extends ManyInst409
  case object O162      extends ManyInst409
  case object O163      extends ManyInst409
  case object O164      extends ManyInst409
  case object O165      extends ManyInst409
  case object O166      extends ManyInst409
  case object O167      extends ManyInst409
  case object O168      extends ManyInst409
  case object O169      extends ManyInst409
  case object O170      extends ManyInst409
  case object O171      extends ManyInst409
  case object O172      extends ManyInst409
  case object O173      extends ManyInst409
  case object O174      extends ManyInst409
  case object O175      extends ManyInst409
  case object O176      extends ManyInst409
  case object O177      extends ManyInst409
  case object O178      extends ManyInst409
  case object O179      extends ManyInst409
  case object O180      extends ManyInst409
  case object O181      extends ManyInst409
  case object O182      extends ManyInst409
  case object O183      extends ManyInst409
  case object O184      extends ManyInst409
  case object O185      extends ManyInst409
  case object O186      extends ManyInst409
  case object O187      extends ManyInst409
  case object O188      extends ManyInst409
  case object O189      extends ManyInst409
  case object O190      extends ManyInst409
  case object O191      extends ManyInst409
  case object O192      extends ManyInst409
  case object O193      extends ManyInst409
  case object O194      extends ManyInst409
  case object O195      extends ManyInst409
  case object O196      extends ManyInst409
  case object O197      extends ManyInst409
  case object O198      extends ManyInst409
  case object O199      extends ManyInst409
  case object O200      extends ManyInst409
  case object O201      extends ManyInst409
  case object O202      extends ManyInst409
  case object O203      extends ManyInst409
  case object O204      extends ManyInst409
  case object O205      extends ManyInst409
  case object O206      extends ManyInst409
  case object O207      extends ManyInst409
  case object O208      extends ManyInst409
  case object O209      extends ManyInst409
  case object O210      extends ManyInst409
  case object O211      extends ManyInst409
  case object O212      extends ManyInst409
  case object O213      extends ManyInst409
  case object O214      extends ManyInst409
  case object O215      extends ManyInst409
  case object O216      extends ManyInst409
  case object O217      extends ManyInst409
  case object O218      extends ManyInst409
  case object O219      extends ManyInst409
  case object O220      extends ManyInst409
  case object O221      extends ManyInst409
  case object O222      extends ManyInst409
  case object O223      extends ManyInst409
  case object O224      extends ManyInst409
  case object O225      extends ManyInst409
  case object O226      extends ManyInst409
  case object O227      extends ManyInst409
  case object O228      extends ManyInst409
  case object O229      extends ManyInst409
  case object O230      extends ManyInst409
  case object O231      extends ManyInst409
  case object O232      extends ManyInst409
  case object O233      extends ManyInst409
  case object O234      extends ManyInst409
  case object O235      extends ManyInst409
  case object O236      extends ManyInst409
  case object O237      extends ManyInst409
  case object O238      extends ManyInst409
  case object O239      extends ManyInst409
  case object O240      extends ManyInst409
  case object O241      extends ManyInst409
  case object O242      extends ManyInst409
  case object O243      extends ManyInst409
  case object O244      extends ManyInst409
  case object O245      extends ManyInst409
  case object O246      extends ManyInst409
  case object O247      extends ManyInst409
  case object O248      extends ManyInst409
  case object O249      extends ManyInst409
  case object O250      extends ManyInst409
  case object O251      extends ManyInst409
  implicit val iEncK1: YamlEncoder[ManyInst409.K1]        = YamlEncoder.derive[ManyInst409.K1]
  implicit val iEncO1: YamlEncoder[ManyInst409.O1.type]   = YamlEncoder.derive[ManyInst409.O1.type]
  implicit val iEncO2: YamlEncoder[ManyInst409.O2.type]   = YamlEncoder.derive[ManyInst409.O2.type]
  implicit val iEncO3: YamlEncoder[ManyInst409.O3.type]   = YamlEncoder.derive[ManyInst409.O3.type]
  implicit val iEncO4: YamlEncoder[ManyInst409.O4.type]   = YamlEncoder.derive[ManyInst409.O4.type]
  implicit val iEncO5: YamlEncoder[ManyInst409.O5.type]   = YamlEncoder.derive[ManyInst409.O5.type]
  implicit val iEncO6: YamlEncoder[ManyInst409.O6.type]   = YamlEncoder.derive[ManyInst409.O6.type]
  implicit val iEncO7: YamlEncoder[ManyInst409.O7.type]   = YamlEncoder.derive[ManyInst409.O7.type]
  implicit val iEncO8: YamlEncoder[ManyInst409.O8.type]   = YamlEncoder.derive[ManyInst409.O8.type]
  implicit val iEncO9: YamlEncoder[ManyInst409.O9.type]   = YamlEncoder.derive[ManyInst409.O9.type]
  implicit val iEncO10: YamlEncoder[ManyInst409.O10.type] = YamlEncoder.derive[ManyInst409.O10.type]
  implicit val iEncO11: YamlEncoder[ManyInst409.O11.type] = YamlEncoder.derive[ManyInst409.O11.type]
  implicit val iEncO12: YamlEncoder[ManyInst409.O12.type] = YamlEncoder.derive[ManyInst409.O12.type]
  implicit val iEncO13: YamlEncoder[ManyInst409.O13.type] = YamlEncoder.derive[ManyInst409.O13.type]
  implicit val iEncO14: YamlEncoder[ManyInst409.O14.type] = YamlEncoder.derive[ManyInst409.O14.type]
  implicit val iEncO15: YamlEncoder[ManyInst409.O15.type] = YamlEncoder.derive[ManyInst409.O15.type]
  implicit val iEncO16: YamlEncoder[ManyInst409.O16.type] = YamlEncoder.derive[ManyInst409.O16.type]
  implicit val iEncO17: YamlEncoder[ManyInst409.O17.type] = YamlEncoder.derive[ManyInst409.O17.type]
  implicit val iEncO18: YamlEncoder[ManyInst409.O18.type] = YamlEncoder.derive[ManyInst409.O18.type]
  implicit val iEncO19: YamlEncoder[ManyInst409.O19.type] = YamlEncoder.derive[ManyInst409.O19.type]
  implicit val iEncO20: YamlEncoder[ManyInst409.O20.type] = YamlEncoder.derive[ManyInst409.O20.type]
  implicit val iEncO21: YamlEncoder[ManyInst409.O21.type] = YamlEncoder.derive[ManyInst409.O21.type]
  implicit val iEncO22: YamlEncoder[ManyInst409.O22.type] = YamlEncoder.derive[ManyInst409.O22.type]
  implicit val iEncO23: YamlEncoder[ManyInst409.O23.type] = YamlEncoder.derive[ManyInst409.O23.type]
  implicit val iEncO24: YamlEncoder[ManyInst409.O24.type] = YamlEncoder.derive[ManyInst409.O24.type]
  implicit val iEncO25: YamlEncoder[ManyInst409.O25.type] = YamlEncoder.derive[ManyInst409.O25.type]
  implicit val iEncO26: YamlEncoder[ManyInst409.O26.type] = YamlEncoder.derive[ManyInst409.O26.type]
  implicit val iEncO27: YamlEncoder[ManyInst409.O27.type] = YamlEncoder.derive[ManyInst409.O27.type]
  implicit val iEncO28: YamlEncoder[ManyInst409.O28.type] = YamlEncoder.derive[ManyInst409.O28.type]
  implicit val iEncO29: YamlEncoder[ManyInst409.O29.type] = YamlEncoder.derive[ManyInst409.O29.type]
  implicit val iEncO30: YamlEncoder[ManyInst409.O30.type] = YamlEncoder.derive[ManyInst409.O30.type]
  implicit val iEncO31: YamlEncoder[ManyInst409.O31.type] = YamlEncoder.derive[ManyInst409.O31.type]
  implicit val iEncO32: YamlEncoder[ManyInst409.O32.type] = YamlEncoder.derive[ManyInst409.O32.type]
  implicit val iEncO33: YamlEncoder[ManyInst409.O33.type] = YamlEncoder.derive[ManyInst409.O33.type]
  implicit val iEncO34: YamlEncoder[ManyInst409.O34.type] = YamlEncoder.derive[ManyInst409.O34.type]
  implicit val iEncO35: YamlEncoder[ManyInst409.O35.type] = YamlEncoder.derive[ManyInst409.O35.type]
  implicit val iEncO36: YamlEncoder[ManyInst409.O36.type] = YamlEncoder.derive[ManyInst409.O36.type]
  implicit val iEncO37: YamlEncoder[ManyInst409.O37.type] = YamlEncoder.derive[ManyInst409.O37.type]
  implicit val iEncO38: YamlEncoder[ManyInst409.O38.type] = YamlEncoder.derive[ManyInst409.O38.type]
  implicit val iEncO39: YamlEncoder[ManyInst409.O39.type] = YamlEncoder.derive[ManyInst409.O39.type]
  implicit val iEncO40: YamlEncoder[ManyInst409.O40.type] = YamlEncoder.derive[ManyInst409.O40.type]
  implicit val iEncO41: YamlEncoder[ManyInst409.O41.type] = YamlEncoder.derive[ManyInst409.O41.type]
  implicit val iEncO42: YamlEncoder[ManyInst409.O42.type] = YamlEncoder.derive[ManyInst409.O42.type]
  implicit val iEncO43: YamlEncoder[ManyInst409.O43.type] = YamlEncoder.derive[ManyInst409.O43.type]
  implicit val iEncO44: YamlEncoder[ManyInst409.O44.type] = YamlEncoder.derive[ManyInst409.O44.type]
  implicit val iEncO45: YamlEncoder[ManyInst409.O45.type] = YamlEncoder.derive[ManyInst409.O45.type]
  implicit val iEncO46: YamlEncoder[ManyInst409.O46.type] = YamlEncoder.derive[ManyInst409.O46.type]
  implicit val iEncO47: YamlEncoder[ManyInst409.O47.type] = YamlEncoder.derive[ManyInst409.O47.type]
  implicit val iEncO48: YamlEncoder[ManyInst409.O48.type] = YamlEncoder.derive[ManyInst409.O48.type]
  implicit val iEncO49: YamlEncoder[ManyInst409.O49.type] = YamlEncoder.derive[ManyInst409.O49.type]
  implicit val iEncO50: YamlEncoder[ManyInst409.O50.type] = YamlEncoder.derive[ManyInst409.O50.type]
  implicit val iEncO51: YamlEncoder[ManyInst409.O51.type] = YamlEncoder.derive[ManyInst409.O51.type]
  implicit val iEncO52: YamlEncoder[ManyInst409.O52.type] = YamlEncoder.derive[ManyInst409.O52.type]
  implicit val iEncO53: YamlEncoder[ManyInst409.O53.type] = YamlEncoder.derive[ManyInst409.O53.type]
  implicit val iEncO54: YamlEncoder[ManyInst409.O54.type] = YamlEncoder.derive[ManyInst409.O54.type]
  implicit val iEncO55: YamlEncoder[ManyInst409.O55.type] = YamlEncoder.derive[ManyInst409.O55.type]
  implicit val iEncO56: YamlEncoder[ManyInst409.O56.type] = YamlEncoder.derive[ManyInst409.O56.type]
  implicit val iEncO57: YamlEncoder[ManyInst409.O57.type] = YamlEncoder.derive[ManyInst409.O57.type]
  implicit val iEncO58: YamlEncoder[ManyInst409.O58.type] = YamlEncoder.derive[ManyInst409.O58.type]
  implicit val iEncO59: YamlEncoder[ManyInst409.O59.type] = YamlEncoder.derive[ManyInst409.O59.type]
  implicit val iEncO60: YamlEncoder[ManyInst409.O60.type] = YamlEncoder.derive[ManyInst409.O60.type]
  implicit val iEncO61: YamlEncoder[ManyInst409.O61.type] = YamlEncoder.derive[ManyInst409.O61.type]
  implicit val iEncO62: YamlEncoder[ManyInst409.O62.type] = YamlEncoder.derive[ManyInst409.O62.type]
  implicit val iEncO63: YamlEncoder[ManyInst409.O63.type] = YamlEncoder.derive[ManyInst409.O63.type]
  implicit val iEncO64: YamlEncoder[ManyInst409.O64.type] = YamlEncoder.derive[ManyInst409.O64.type]
  implicit val iEncO65: YamlEncoder[ManyInst409.O65.type] = YamlEncoder.derive[ManyInst409.O65.type]
  implicit val iEncO66: YamlEncoder[ManyInst409.O66.type] = YamlEncoder.derive[ManyInst409.O66.type]
  implicit val iEncO67: YamlEncoder[ManyInst409.O67.type] = YamlEncoder.derive[ManyInst409.O67.type]
  implicit val iEncO68: YamlEncoder[ManyInst409.O68.type] = YamlEncoder.derive[ManyInst409.O68.type]
  implicit val iEncO69: YamlEncoder[ManyInst409.O69.type] = YamlEncoder.derive[ManyInst409.O69.type]
  implicit val iEncO70: YamlEncoder[ManyInst409.O70.type] = YamlEncoder.derive[ManyInst409.O70.type]
  implicit val iEncO71: YamlEncoder[ManyInst409.O71.type] = YamlEncoder.derive[ManyInst409.O71.type]
  implicit val iEncO72: YamlEncoder[ManyInst409.O72.type] = YamlEncoder.derive[ManyInst409.O72.type]
  implicit val iEncO73: YamlEncoder[ManyInst409.O73.type] = YamlEncoder.derive[ManyInst409.O73.type]
  implicit val iEncO74: YamlEncoder[ManyInst409.O74.type] = YamlEncoder.derive[ManyInst409.O74.type]
  implicit val iEncO75: YamlEncoder[ManyInst409.O75.type] = YamlEncoder.derive[ManyInst409.O75.type]
  implicit val iEncO76: YamlEncoder[ManyInst409.O76.type] = YamlEncoder.derive[ManyInst409.O76.type]
  implicit val iEncO77: YamlEncoder[ManyInst409.O77.type] = YamlEncoder.derive[ManyInst409.O77.type]
  implicit val iEncO78: YamlEncoder[ManyInst409.O78.type] = YamlEncoder.derive[ManyInst409.O78.type]
  implicit val iEncO79: YamlEncoder[ManyInst409.O79.type] = YamlEncoder.derive[ManyInst409.O79.type]
  implicit val iEncO80: YamlEncoder[ManyInst409.O80.type] = YamlEncoder.derive[ManyInst409.O80.type]
  implicit val iEncO81: YamlEncoder[ManyInst409.O81.type] = YamlEncoder.derive[ManyInst409.O81.type]
  implicit val iEncO82: YamlEncoder[ManyInst409.O82.type] = YamlEncoder.derive[ManyInst409.O82.type]
  implicit val iEncO83: YamlEncoder[ManyInst409.O83.type] = YamlEncoder.derive[ManyInst409.O83.type]
  implicit val iEncO84: YamlEncoder[ManyInst409.O84.type] = YamlEncoder.derive[ManyInst409.O84.type]
  implicit val iEncO85: YamlEncoder[ManyInst409.O85.type] = YamlEncoder.derive[ManyInst409.O85.type]
  implicit val iEncO86: YamlEncoder[ManyInst409.O86.type] = YamlEncoder.derive[ManyInst409.O86.type]
  implicit val iEncO87: YamlEncoder[ManyInst409.O87.type] = YamlEncoder.derive[ManyInst409.O87.type]
  implicit val iEncO88: YamlEncoder[ManyInst409.O88.type] = YamlEncoder.derive[ManyInst409.O88.type]
  implicit val iEncO89: YamlEncoder[ManyInst409.O89.type] = YamlEncoder.derive[ManyInst409.O89.type]
  implicit val iEncO90: YamlEncoder[ManyInst409.O90.type] = YamlEncoder.derive[ManyInst409.O90.type]
  implicit val iEncO91: YamlEncoder[ManyInst409.O91.type] = YamlEncoder.derive[ManyInst409.O91.type]
  implicit val iEncO92: YamlEncoder[ManyInst409.O92.type] = YamlEncoder.derive[ManyInst409.O92.type]
  implicit val iEncO93: YamlEncoder[ManyInst409.O93.type] = YamlEncoder.derive[ManyInst409.O93.type]
  implicit val iEncO94: YamlEncoder[ManyInst409.O94.type] = YamlEncoder.derive[ManyInst409.O94.type]
  implicit val iEncO95: YamlEncoder[ManyInst409.O95.type] = YamlEncoder.derive[ManyInst409.O95.type]
  implicit val iEncO96: YamlEncoder[ManyInst409.O96.type] = YamlEncoder.derive[ManyInst409.O96.type]
  implicit val iEncO97: YamlEncoder[ManyInst409.O97.type] = YamlEncoder.derive[ManyInst409.O97.type]
  implicit val iEncO98: YamlEncoder[ManyInst409.O98.type] = YamlEncoder.derive[ManyInst409.O98.type]
  implicit val iEncO99: YamlEncoder[ManyInst409.O99.type] = YamlEncoder.derive[ManyInst409.O99.type]
  implicit val iEncO100: YamlEncoder[ManyInst409.O100.type] =
    YamlEncoder.derive[ManyInst409.O100.type]
  implicit val iEncO101: YamlEncoder[ManyInst409.O101.type] =
    YamlEncoder.derive[ManyInst409.O101.type]
  implicit val iEncO102: YamlEncoder[ManyInst409.O102.type] =
    YamlEncoder.derive[ManyInst409.O102.type]
  implicit val iEncO103: YamlEncoder[ManyInst409.O103.type] =
    YamlEncoder.derive[ManyInst409.O103.type]
  implicit val iEncO104: YamlEncoder[ManyInst409.O104.type] =
    YamlEncoder.derive[ManyInst409.O104.type]
  implicit val iEncO105: YamlEncoder[ManyInst409.O105.type] =
    YamlEncoder.derive[ManyInst409.O105.type]
  implicit val iEncO106: YamlEncoder[ManyInst409.O106.type] =
    YamlEncoder.derive[ManyInst409.O106.type]
  implicit val iEncO107: YamlEncoder[ManyInst409.O107.type] =
    YamlEncoder.derive[ManyInst409.O107.type]
  implicit val iEncO108: YamlEncoder[ManyInst409.O108.type] =
    YamlEncoder.derive[ManyInst409.O108.type]
  implicit val iEncO109: YamlEncoder[ManyInst409.O109.type] =
    YamlEncoder.derive[ManyInst409.O109.type]
  implicit val iEncO110: YamlEncoder[ManyInst409.O110.type] =
    YamlEncoder.derive[ManyInst409.O110.type]
  implicit val iEncO111: YamlEncoder[ManyInst409.O111.type] =
    YamlEncoder.derive[ManyInst409.O111.type]
  implicit val iEncO112: YamlEncoder[ManyInst409.O112.type] =
    YamlEncoder.derive[ManyInst409.O112.type]
  implicit val iEncO113: YamlEncoder[ManyInst409.O113.type] =
    YamlEncoder.derive[ManyInst409.O113.type]
  implicit val iEncO114: YamlEncoder[ManyInst409.O114.type] =
    YamlEncoder.derive[ManyInst409.O114.type]
  implicit val iEncO115: YamlEncoder[ManyInst409.O115.type] =
    YamlEncoder.derive[ManyInst409.O115.type]
  implicit val iEncO116: YamlEncoder[ManyInst409.O116.type] =
    YamlEncoder.derive[ManyInst409.O116.type]
  implicit val iEncO117: YamlEncoder[ManyInst409.O117.type] =
    YamlEncoder.derive[ManyInst409.O117.type]
  implicit val iEncO118: YamlEncoder[ManyInst409.O118.type] =
    YamlEncoder.derive[ManyInst409.O118.type]
  implicit val iEncO119: YamlEncoder[ManyInst409.O119.type] =
    YamlEncoder.derive[ManyInst409.O119.type]
  implicit val iEncO120: YamlEncoder[ManyInst409.O120.type] =
    YamlEncoder.derive[ManyInst409.O120.type]
  implicit val iEncO121: YamlEncoder[ManyInst409.O121.type] =
    YamlEncoder.derive[ManyInst409.O121.type]
  implicit val iEncO122: YamlEncoder[ManyInst409.O122.type] =
    YamlEncoder.derive[ManyInst409.O122.type]
  implicit val iEncO123: YamlEncoder[ManyInst409.O123.type] =
    YamlEncoder.derive[ManyInst409.O123.type]
  implicit val iEncO124: YamlEncoder[ManyInst409.O124.type] =
    YamlEncoder.derive[ManyInst409.O124.type]
  implicit val iEncO125: YamlEncoder[ManyInst409.O125.type] =
    YamlEncoder.derive[ManyInst409.O125.type]
  implicit val iEncO126: YamlEncoder[ManyInst409.O126.type] =
    YamlEncoder.derive[ManyInst409.O126.type]
  implicit val iEncO127: YamlEncoder[ManyInst409.O127.type] =
    YamlEncoder.derive[ManyInst409.O127.type]
  implicit val iEncO128: YamlEncoder[ManyInst409.O128.type] =
    YamlEncoder.derive[ManyInst409.O128.type]
  implicit val iEncO129: YamlEncoder[ManyInst409.O129.type] =
    YamlEncoder.derive[ManyInst409.O129.type]
  implicit val iEncO130: YamlEncoder[ManyInst409.O130.type] =
    YamlEncoder.derive[ManyInst409.O130.type]
  implicit val iEncO131: YamlEncoder[ManyInst409.O131.type] =
    YamlEncoder.derive[ManyInst409.O131.type]
  implicit val iEncO132: YamlEncoder[ManyInst409.O132.type] =
    YamlEncoder.derive[ManyInst409.O132.type]
  implicit val iEncO133: YamlEncoder[ManyInst409.O133.type] =
    YamlEncoder.derive[ManyInst409.O133.type]
  implicit val iEncO134: YamlEncoder[ManyInst409.O134.type] =
    YamlEncoder.derive[ManyInst409.O134.type]
  implicit val iEncO135: YamlEncoder[ManyInst409.O135.type] =
    YamlEncoder.derive[ManyInst409.O135.type]
  implicit val iEncO136: YamlEncoder[ManyInst409.O136.type] =
    YamlEncoder.derive[ManyInst409.O136.type]
  implicit val iEncO137: YamlEncoder[ManyInst409.O137.type] =
    YamlEncoder.derive[ManyInst409.O137.type]
  implicit val iEncO138: YamlEncoder[ManyInst409.O138.type] =
    YamlEncoder.derive[ManyInst409.O138.type]
  implicit val iEncO139: YamlEncoder[ManyInst409.O139.type] =
    YamlEncoder.derive[ManyInst409.O139.type]
  implicit val iEncO140: YamlEncoder[ManyInst409.O140.type] =
    YamlEncoder.derive[ManyInst409.O140.type]
  implicit val iEncO141: YamlEncoder[ManyInst409.O141.type] =
    YamlEncoder.derive[ManyInst409.O141.type]
  implicit val iEncO142: YamlEncoder[ManyInst409.O142.type] =
    YamlEncoder.derive[ManyInst409.O142.type]
  implicit val iEncO143: YamlEncoder[ManyInst409.O143.type] =
    YamlEncoder.derive[ManyInst409.O143.type]
  implicit val iEncO144: YamlEncoder[ManyInst409.O144.type] =
    YamlEncoder.derive[ManyInst409.O144.type]
  implicit val iEncO145: YamlEncoder[ManyInst409.O145.type] =
    YamlEncoder.derive[ManyInst409.O145.type]
  implicit val iEncO146: YamlEncoder[ManyInst409.O146.type] =
    YamlEncoder.derive[ManyInst409.O146.type]
  implicit val iEncO147: YamlEncoder[ManyInst409.O147.type] =
    YamlEncoder.derive[ManyInst409.O147.type]
  implicit val iEncO148: YamlEncoder[ManyInst409.O148.type] =
    YamlEncoder.derive[ManyInst409.O148.type]
  implicit val iEncO149: YamlEncoder[ManyInst409.O149.type] =
    YamlEncoder.derive[ManyInst409.O149.type]
  implicit val iEncO150: YamlEncoder[ManyInst409.O150.type] =
    YamlEncoder.derive[ManyInst409.O150.type]
  implicit val iEncO151: YamlEncoder[ManyInst409.O151.type] =
    YamlEncoder.derive[ManyInst409.O151.type]
  implicit val iEncO152: YamlEncoder[ManyInst409.O152.type] =
    YamlEncoder.derive[ManyInst409.O152.type]
  implicit val iEncO153: YamlEncoder[ManyInst409.O153.type] =
    YamlEncoder.derive[ManyInst409.O153.type]
  implicit val iEncO154: YamlEncoder[ManyInst409.O154.type] =
    YamlEncoder.derive[ManyInst409.O154.type]
  implicit val iEncO155: YamlEncoder[ManyInst409.O155.type] =
    YamlEncoder.derive[ManyInst409.O155.type]
  implicit val iEncO156: YamlEncoder[ManyInst409.O156.type] =
    YamlEncoder.derive[ManyInst409.O156.type]
  implicit val iEncO157: YamlEncoder[ManyInst409.O157.type] =
    YamlEncoder.derive[ManyInst409.O157.type]
  implicit val iEncO158: YamlEncoder[ManyInst409.O158.type] =
    YamlEncoder.derive[ManyInst409.O158.type]
  implicit val iEncO159: YamlEncoder[ManyInst409.O159.type] =
    YamlEncoder.derive[ManyInst409.O159.type]
  implicit val iEncO160: YamlEncoder[ManyInst409.O160.type] =
    YamlEncoder.derive[ManyInst409.O160.type]
  implicit val iEncO161: YamlEncoder[ManyInst409.O161.type] =
    YamlEncoder.derive[ManyInst409.O161.type]
  implicit val iEncO162: YamlEncoder[ManyInst409.O162.type] =
    YamlEncoder.derive[ManyInst409.O162.type]
  implicit val iEncO163: YamlEncoder[ManyInst409.O163.type] =
    YamlEncoder.derive[ManyInst409.O163.type]
  implicit val iEncO164: YamlEncoder[ManyInst409.O164.type] =
    YamlEncoder.derive[ManyInst409.O164.type]
  implicit val iEncO165: YamlEncoder[ManyInst409.O165.type] =
    YamlEncoder.derive[ManyInst409.O165.type]
  implicit val iEncO166: YamlEncoder[ManyInst409.O166.type] =
    YamlEncoder.derive[ManyInst409.O166.type]
  implicit val iEncO167: YamlEncoder[ManyInst409.O167.type] =
    YamlEncoder.derive[ManyInst409.O167.type]
  implicit val iEncO168: YamlEncoder[ManyInst409.O168.type] =
    YamlEncoder.derive[ManyInst409.O168.type]
  implicit val iEncO169: YamlEncoder[ManyInst409.O169.type] =
    YamlEncoder.derive[ManyInst409.O169.type]
  implicit val iEncO170: YamlEncoder[ManyInst409.O170.type] =
    YamlEncoder.derive[ManyInst409.O170.type]
  implicit val iEncO171: YamlEncoder[ManyInst409.O171.type] =
    YamlEncoder.derive[ManyInst409.O171.type]
  implicit val iEncO172: YamlEncoder[ManyInst409.O172.type] =
    YamlEncoder.derive[ManyInst409.O172.type]
  implicit val iEncO173: YamlEncoder[ManyInst409.O173.type] =
    YamlEncoder.derive[ManyInst409.O173.type]
  implicit val iEncO174: YamlEncoder[ManyInst409.O174.type] =
    YamlEncoder.derive[ManyInst409.O174.type]
  implicit val iEncO175: YamlEncoder[ManyInst409.O175.type] =
    YamlEncoder.derive[ManyInst409.O175.type]
  implicit val iEncO176: YamlEncoder[ManyInst409.O176.type] =
    YamlEncoder.derive[ManyInst409.O176.type]
  implicit val iEncO177: YamlEncoder[ManyInst409.O177.type] =
    YamlEncoder.derive[ManyInst409.O177.type]
  implicit val iEncO178: YamlEncoder[ManyInst409.O178.type] =
    YamlEncoder.derive[ManyInst409.O178.type]
  implicit val iEncO179: YamlEncoder[ManyInst409.O179.type] =
    YamlEncoder.derive[ManyInst409.O179.type]
  implicit val iEncO180: YamlEncoder[ManyInst409.O180.type] =
    YamlEncoder.derive[ManyInst409.O180.type]
  implicit val iEncO181: YamlEncoder[ManyInst409.O181.type] =
    YamlEncoder.derive[ManyInst409.O181.type]
  implicit val iEncO182: YamlEncoder[ManyInst409.O182.type] =
    YamlEncoder.derive[ManyInst409.O182.type]
  implicit val iEncO183: YamlEncoder[ManyInst409.O183.type] =
    YamlEncoder.derive[ManyInst409.O183.type]
  implicit val iEncO184: YamlEncoder[ManyInst409.O184.type] =
    YamlEncoder.derive[ManyInst409.O184.type]
  implicit val iEncO185: YamlEncoder[ManyInst409.O185.type] =
    YamlEncoder.derive[ManyInst409.O185.type]
  implicit val iEncO186: YamlEncoder[ManyInst409.O186.type] =
    YamlEncoder.derive[ManyInst409.O186.type]
  implicit val iEncO187: YamlEncoder[ManyInst409.O187.type] =
    YamlEncoder.derive[ManyInst409.O187.type]
  implicit val iEncO188: YamlEncoder[ManyInst409.O188.type] =
    YamlEncoder.derive[ManyInst409.O188.type]
  implicit val iEncO189: YamlEncoder[ManyInst409.O189.type] =
    YamlEncoder.derive[ManyInst409.O189.type]
  implicit val iEncO190: YamlEncoder[ManyInst409.O190.type] =
    YamlEncoder.derive[ManyInst409.O190.type]
  implicit val iEncO191: YamlEncoder[ManyInst409.O191.type] =
    YamlEncoder.derive[ManyInst409.O191.type]
  implicit val iEncO192: YamlEncoder[ManyInst409.O192.type] =
    YamlEncoder.derive[ManyInst409.O192.type]
  implicit val iEncO193: YamlEncoder[ManyInst409.O193.type] =
    YamlEncoder.derive[ManyInst409.O193.type]
  implicit val iEncO194: YamlEncoder[ManyInst409.O194.type] =
    YamlEncoder.derive[ManyInst409.O194.type]
  implicit val iEncO195: YamlEncoder[ManyInst409.O195.type] =
    YamlEncoder.derive[ManyInst409.O195.type]
  implicit val iEncO196: YamlEncoder[ManyInst409.O196.type] =
    YamlEncoder.derive[ManyInst409.O196.type]
  implicit val iEncO197: YamlEncoder[ManyInst409.O197.type] =
    YamlEncoder.derive[ManyInst409.O197.type]
  implicit val iEncO198: YamlEncoder[ManyInst409.O198.type] =
    YamlEncoder.derive[ManyInst409.O198.type]
  implicit val iEncO199: YamlEncoder[ManyInst409.O199.type] =
    YamlEncoder.derive[ManyInst409.O199.type]
  implicit val iEncO200: YamlEncoder[ManyInst409.O200.type] =
    YamlEncoder.derive[ManyInst409.O200.type]
  implicit val iEncO201: YamlEncoder[ManyInst409.O201.type] =
    YamlEncoder.derive[ManyInst409.O201.type]
  implicit val iEncO202: YamlEncoder[ManyInst409.O202.type] =
    YamlEncoder.derive[ManyInst409.O202.type]
  implicit val iEncO203: YamlEncoder[ManyInst409.O203.type] =
    YamlEncoder.derive[ManyInst409.O203.type]
  implicit val iEncO204: YamlEncoder[ManyInst409.O204.type] =
    YamlEncoder.derive[ManyInst409.O204.type]
  implicit val iEncO205: YamlEncoder[ManyInst409.O205.type] =
    YamlEncoder.derive[ManyInst409.O205.type]
  implicit val iEncO206: YamlEncoder[ManyInst409.O206.type] =
    YamlEncoder.derive[ManyInst409.O206.type]
  implicit val iEncO207: YamlEncoder[ManyInst409.O207.type] =
    YamlEncoder.derive[ManyInst409.O207.type]
  implicit val iEncO208: YamlEncoder[ManyInst409.O208.type] =
    YamlEncoder.derive[ManyInst409.O208.type]
  implicit val iEncO209: YamlEncoder[ManyInst409.O209.type] =
    YamlEncoder.derive[ManyInst409.O209.type]
  implicit val iEncO210: YamlEncoder[ManyInst409.O210.type] =
    YamlEncoder.derive[ManyInst409.O210.type]
  implicit val iEncO211: YamlEncoder[ManyInst409.O211.type] =
    YamlEncoder.derive[ManyInst409.O211.type]
  implicit val iEncO212: YamlEncoder[ManyInst409.O212.type] =
    YamlEncoder.derive[ManyInst409.O212.type]
  implicit val iEncO213: YamlEncoder[ManyInst409.O213.type] =
    YamlEncoder.derive[ManyInst409.O213.type]
  implicit val iEncO214: YamlEncoder[ManyInst409.O214.type] =
    YamlEncoder.derive[ManyInst409.O214.type]
  implicit val iEncO215: YamlEncoder[ManyInst409.O215.type] =
    YamlEncoder.derive[ManyInst409.O215.type]
  implicit val iEncO216: YamlEncoder[ManyInst409.O216.type] =
    YamlEncoder.derive[ManyInst409.O216.type]
  implicit val iEncO217: YamlEncoder[ManyInst409.O217.type] =
    YamlEncoder.derive[ManyInst409.O217.type]
  implicit val iEncO218: YamlEncoder[ManyInst409.O218.type] =
    YamlEncoder.derive[ManyInst409.O218.type]
  implicit val iEncO219: YamlEncoder[ManyInst409.O219.type] =
    YamlEncoder.derive[ManyInst409.O219.type]
  implicit val iEncO220: YamlEncoder[ManyInst409.O220.type] =
    YamlEncoder.derive[ManyInst409.O220.type]
  implicit val iEncO221: YamlEncoder[ManyInst409.O221.type] =
    YamlEncoder.derive[ManyInst409.O221.type]
  implicit val iEncO222: YamlEncoder[ManyInst409.O222.type] =
    YamlEncoder.derive[ManyInst409.O222.type]
  implicit val iEncO223: YamlEncoder[ManyInst409.O223.type] =
    YamlEncoder.derive[ManyInst409.O223.type]
  implicit val iEncO224: YamlEncoder[ManyInst409.O224.type] =
    YamlEncoder.derive[ManyInst409.O224.type]
  implicit val iEncO225: YamlEncoder[ManyInst409.O225.type] =
    YamlEncoder.derive[ManyInst409.O225.type]
  implicit val iEncO226: YamlEncoder[ManyInst409.O226.type] =
    YamlEncoder.derive[ManyInst409.O226.type]
  implicit val iEncO227: YamlEncoder[ManyInst409.O227.type] =
    YamlEncoder.derive[ManyInst409.O227.type]
  implicit val iEncO228: YamlEncoder[ManyInst409.O228.type] =
    YamlEncoder.derive[ManyInst409.O228.type]
  implicit val iEncO229: YamlEncoder[ManyInst409.O229.type] =
    YamlEncoder.derive[ManyInst409.O229.type]
  implicit val iEncO230: YamlEncoder[ManyInst409.O230.type] =
    YamlEncoder.derive[ManyInst409.O230.type]
  implicit val iEncO231: YamlEncoder[ManyInst409.O231.type] =
    YamlEncoder.derive[ManyInst409.O231.type]
  implicit val iEncO232: YamlEncoder[ManyInst409.O232.type] =
    YamlEncoder.derive[ManyInst409.O232.type]
  implicit val iEncO233: YamlEncoder[ManyInst409.O233.type] =
    YamlEncoder.derive[ManyInst409.O233.type]
  implicit val iEncO234: YamlEncoder[ManyInst409.O234.type] =
    YamlEncoder.derive[ManyInst409.O234.type]
  implicit val iEncO235: YamlEncoder[ManyInst409.O235.type] =
    YamlEncoder.derive[ManyInst409.O235.type]
  implicit val iEncO236: YamlEncoder[ManyInst409.O236.type] =
    YamlEncoder.derive[ManyInst409.O236.type]
  implicit val iEncO237: YamlEncoder[ManyInst409.O237.type] =
    YamlEncoder.derive[ManyInst409.O237.type]
  implicit val iEncO238: YamlEncoder[ManyInst409.O238.type] =
    YamlEncoder.derive[ManyInst409.O238.type]
  implicit val iEncO239: YamlEncoder[ManyInst409.O239.type] =
    YamlEncoder.derive[ManyInst409.O239.type]
  implicit val iEncO240: YamlEncoder[ManyInst409.O240.type] =
    YamlEncoder.derive[ManyInst409.O240.type]
  implicit val iEncO241: YamlEncoder[ManyInst409.O241.type] =
    YamlEncoder.derive[ManyInst409.O241.type]
  implicit val iEncO242: YamlEncoder[ManyInst409.O242.type] =
    YamlEncoder.derive[ManyInst409.O242.type]
  implicit val iEncO243: YamlEncoder[ManyInst409.O243.type] =
    YamlEncoder.derive[ManyInst409.O243.type]
  implicit val iEncO244: YamlEncoder[ManyInst409.O244.type] =
    YamlEncoder.derive[ManyInst409.O244.type]
  implicit val iEncO245: YamlEncoder[ManyInst409.O245.type] =
    YamlEncoder.derive[ManyInst409.O245.type]
  implicit val iEncO246: YamlEncoder[ManyInst409.O246.type] =
    YamlEncoder.derive[ManyInst409.O246.type]
  implicit val iEncO247: YamlEncoder[ManyInst409.O247.type] =
    YamlEncoder.derive[ManyInst409.O247.type]
  implicit val iEncO248: YamlEncoder[ManyInst409.O248.type] =
    YamlEncoder.derive[ManyInst409.O248.type]
  implicit val iEncO249: YamlEncoder[ManyInst409.O249.type] =
    YamlEncoder.derive[ManyInst409.O249.type]
  implicit val iEncO250: YamlEncoder[ManyInst409.O250.type] =
    YamlEncoder.derive[ManyInst409.O250.type]
  implicit val iEncO251: YamlEncoder[ManyInst409.O251.type] =
    YamlEncoder.derive[ManyInst409.O251.type]
  implicit val iDecK1: YamlDecoder[ManyInst409.K1]        = YamlDecoder.derive[ManyInst409.K1]
  implicit val iDecO1: YamlDecoder[ManyInst409.O1.type]   = YamlDecoder.derive[ManyInst409.O1.type]
  implicit val iDecO2: YamlDecoder[ManyInst409.O2.type]   = YamlDecoder.derive[ManyInst409.O2.type]
  implicit val iDecO3: YamlDecoder[ManyInst409.O3.type]   = YamlDecoder.derive[ManyInst409.O3.type]
  implicit val iDecO4: YamlDecoder[ManyInst409.O4.type]   = YamlDecoder.derive[ManyInst409.O4.type]
  implicit val iDecO5: YamlDecoder[ManyInst409.O5.type]   = YamlDecoder.derive[ManyInst409.O5.type]
  implicit val iDecO6: YamlDecoder[ManyInst409.O6.type]   = YamlDecoder.derive[ManyInst409.O6.type]
  implicit val iDecO7: YamlDecoder[ManyInst409.O7.type]   = YamlDecoder.derive[ManyInst409.O7.type]
  implicit val iDecO8: YamlDecoder[ManyInst409.O8.type]   = YamlDecoder.derive[ManyInst409.O8.type]
  implicit val iDecO9: YamlDecoder[ManyInst409.O9.type]   = YamlDecoder.derive[ManyInst409.O9.type]
  implicit val iDecO10: YamlDecoder[ManyInst409.O10.type] = YamlDecoder.derive[ManyInst409.O10.type]
  implicit val iDecO11: YamlDecoder[ManyInst409.O11.type] = YamlDecoder.derive[ManyInst409.O11.type]
  implicit val iDecO12: YamlDecoder[ManyInst409.O12.type] = YamlDecoder.derive[ManyInst409.O12.type]
  implicit val iDecO13: YamlDecoder[ManyInst409.O13.type] = YamlDecoder.derive[ManyInst409.O13.type]
  implicit val iDecO14: YamlDecoder[ManyInst409.O14.type] = YamlDecoder.derive[ManyInst409.O14.type]
  implicit val iDecO15: YamlDecoder[ManyInst409.O15.type] = YamlDecoder.derive[ManyInst409.O15.type]
  implicit val iDecO16: YamlDecoder[ManyInst409.O16.type] = YamlDecoder.derive[ManyInst409.O16.type]
  implicit val iDecO17: YamlDecoder[ManyInst409.O17.type] = YamlDecoder.derive[ManyInst409.O17.type]
  implicit val iDecO18: YamlDecoder[ManyInst409.O18.type] = YamlDecoder.derive[ManyInst409.O18.type]
  implicit val iDecO19: YamlDecoder[ManyInst409.O19.type] = YamlDecoder.derive[ManyInst409.O19.type]
  implicit val iDecO20: YamlDecoder[ManyInst409.O20.type] = YamlDecoder.derive[ManyInst409.O20.type]
  implicit val iDecO21: YamlDecoder[ManyInst409.O21.type] = YamlDecoder.derive[ManyInst409.O21.type]
  implicit val iDecO22: YamlDecoder[ManyInst409.O22.type] = YamlDecoder.derive[ManyInst409.O22.type]
  implicit val iDecO23: YamlDecoder[ManyInst409.O23.type] = YamlDecoder.derive[ManyInst409.O23.type]
  implicit val iDecO24: YamlDecoder[ManyInst409.O24.type] = YamlDecoder.derive[ManyInst409.O24.type]
  implicit val iDecO25: YamlDecoder[ManyInst409.O25.type] = YamlDecoder.derive[ManyInst409.O25.type]
  implicit val iDecO26: YamlDecoder[ManyInst409.O26.type] = YamlDecoder.derive[ManyInst409.O26.type]
  implicit val iDecO27: YamlDecoder[ManyInst409.O27.type] = YamlDecoder.derive[ManyInst409.O27.type]
  implicit val iDecO28: YamlDecoder[ManyInst409.O28.type] = YamlDecoder.derive[ManyInst409.O28.type]
  implicit val iDecO29: YamlDecoder[ManyInst409.O29.type] = YamlDecoder.derive[ManyInst409.O29.type]
  implicit val iDecO30: YamlDecoder[ManyInst409.O30.type] = YamlDecoder.derive[ManyInst409.O30.type]
  implicit val iDecO31: YamlDecoder[ManyInst409.O31.type] = YamlDecoder.derive[ManyInst409.O31.type]
  implicit val iDecO32: YamlDecoder[ManyInst409.O32.type] = YamlDecoder.derive[ManyInst409.O32.type]
  implicit val iDecO33: YamlDecoder[ManyInst409.O33.type] = YamlDecoder.derive[ManyInst409.O33.type]
  implicit val iDecO34: YamlDecoder[ManyInst409.O34.type] = YamlDecoder.derive[ManyInst409.O34.type]
  implicit val iDecO35: YamlDecoder[ManyInst409.O35.type] = YamlDecoder.derive[ManyInst409.O35.type]
  implicit val iDecO36: YamlDecoder[ManyInst409.O36.type] = YamlDecoder.derive[ManyInst409.O36.type]
  implicit val iDecO37: YamlDecoder[ManyInst409.O37.type] = YamlDecoder.derive[ManyInst409.O37.type]
  implicit val iDecO38: YamlDecoder[ManyInst409.O38.type] = YamlDecoder.derive[ManyInst409.O38.type]
  implicit val iDecO39: YamlDecoder[ManyInst409.O39.type] = YamlDecoder.derive[ManyInst409.O39.type]
  implicit val iDecO40: YamlDecoder[ManyInst409.O40.type] = YamlDecoder.derive[ManyInst409.O40.type]
  implicit val iDecO41: YamlDecoder[ManyInst409.O41.type] = YamlDecoder.derive[ManyInst409.O41.type]
  implicit val iDecO42: YamlDecoder[ManyInst409.O42.type] = YamlDecoder.derive[ManyInst409.O42.type]
  implicit val iDecO43: YamlDecoder[ManyInst409.O43.type] = YamlDecoder.derive[ManyInst409.O43.type]
  implicit val iDecO44: YamlDecoder[ManyInst409.O44.type] = YamlDecoder.derive[ManyInst409.O44.type]
  implicit val iDecO45: YamlDecoder[ManyInst409.O45.type] = YamlDecoder.derive[ManyInst409.O45.type]
  implicit val iDecO46: YamlDecoder[ManyInst409.O46.type] = YamlDecoder.derive[ManyInst409.O46.type]
  implicit val iDecO47: YamlDecoder[ManyInst409.O47.type] = YamlDecoder.derive[ManyInst409.O47.type]
  implicit val iDecO48: YamlDecoder[ManyInst409.O48.type] = YamlDecoder.derive[ManyInst409.O48.type]
  implicit val iDecO49: YamlDecoder[ManyInst409.O49.type] = YamlDecoder.derive[ManyInst409.O49.type]
  implicit val iDecO50: YamlDecoder[ManyInst409.O50.type] = YamlDecoder.derive[ManyInst409.O50.type]
  implicit val iDecO51: YamlDecoder[ManyInst409.O51.type] = YamlDecoder.derive[ManyInst409.O51.type]
  implicit val iDecO52: YamlDecoder[ManyInst409.O52.type] = YamlDecoder.derive[ManyInst409.O52.type]
  implicit val iDecO53: YamlDecoder[ManyInst409.O53.type] = YamlDecoder.derive[ManyInst409.O53.type]
  implicit val iDecO54: YamlDecoder[ManyInst409.O54.type] = YamlDecoder.derive[ManyInst409.O54.type]
  implicit val iDecO55: YamlDecoder[ManyInst409.O55.type] = YamlDecoder.derive[ManyInst409.O55.type]
  implicit val iDecO56: YamlDecoder[ManyInst409.O56.type] = YamlDecoder.derive[ManyInst409.O56.type]
  implicit val iDecO57: YamlDecoder[ManyInst409.O57.type] = YamlDecoder.derive[ManyInst409.O57.type]
  implicit val iDecO58: YamlDecoder[ManyInst409.O58.type] = YamlDecoder.derive[ManyInst409.O58.type]
  implicit val iDecO59: YamlDecoder[ManyInst409.O59.type] = YamlDecoder.derive[ManyInst409.O59.type]
  implicit val iDecO60: YamlDecoder[ManyInst409.O60.type] = YamlDecoder.derive[ManyInst409.O60.type]
  implicit val iDecO61: YamlDecoder[ManyInst409.O61.type] = YamlDecoder.derive[ManyInst409.O61.type]
  implicit val iDecO62: YamlDecoder[ManyInst409.O62.type] = YamlDecoder.derive[ManyInst409.O62.type]
  implicit val iDecO63: YamlDecoder[ManyInst409.O63.type] = YamlDecoder.derive[ManyInst409.O63.type]
  implicit val iDecO64: YamlDecoder[ManyInst409.O64.type] = YamlDecoder.derive[ManyInst409.O64.type]
  implicit val iDecO65: YamlDecoder[ManyInst409.O65.type] = YamlDecoder.derive[ManyInst409.O65.type]
  implicit val iDecO66: YamlDecoder[ManyInst409.O66.type] = YamlDecoder.derive[ManyInst409.O66.type]
  implicit val iDecO67: YamlDecoder[ManyInst409.O67.type] = YamlDecoder.derive[ManyInst409.O67.type]
  implicit val iDecO68: YamlDecoder[ManyInst409.O68.type] = YamlDecoder.derive[ManyInst409.O68.type]
  implicit val iDecO69: YamlDecoder[ManyInst409.O69.type] = YamlDecoder.derive[ManyInst409.O69.type]
  implicit val iDecO70: YamlDecoder[ManyInst409.O70.type] = YamlDecoder.derive[ManyInst409.O70.type]
  implicit val iDecO71: YamlDecoder[ManyInst409.O71.type] = YamlDecoder.derive[ManyInst409.O71.type]
  implicit val iDecO72: YamlDecoder[ManyInst409.O72.type] = YamlDecoder.derive[ManyInst409.O72.type]
  implicit val iDecO73: YamlDecoder[ManyInst409.O73.type] = YamlDecoder.derive[ManyInst409.O73.type]
  implicit val iDecO74: YamlDecoder[ManyInst409.O74.type] = YamlDecoder.derive[ManyInst409.O74.type]
  implicit val iDecO75: YamlDecoder[ManyInst409.O75.type] = YamlDecoder.derive[ManyInst409.O75.type]
  implicit val iDecO76: YamlDecoder[ManyInst409.O76.type] = YamlDecoder.derive[ManyInst409.O76.type]
  implicit val iDecO77: YamlDecoder[ManyInst409.O77.type] = YamlDecoder.derive[ManyInst409.O77.type]
  implicit val iDecO78: YamlDecoder[ManyInst409.O78.type] = YamlDecoder.derive[ManyInst409.O78.type]
  implicit val iDecO79: YamlDecoder[ManyInst409.O79.type] = YamlDecoder.derive[ManyInst409.O79.type]
  implicit val iDecO80: YamlDecoder[ManyInst409.O80.type] = YamlDecoder.derive[ManyInst409.O80.type]
  implicit val iDecO81: YamlDecoder[ManyInst409.O81.type] = YamlDecoder.derive[ManyInst409.O81.type]
  implicit val iDecO82: YamlDecoder[ManyInst409.O82.type] = YamlDecoder.derive[ManyInst409.O82.type]
  implicit val iDecO83: YamlDecoder[ManyInst409.O83.type] = YamlDecoder.derive[ManyInst409.O83.type]
  implicit val iDecO84: YamlDecoder[ManyInst409.O84.type] = YamlDecoder.derive[ManyInst409.O84.type]
  implicit val iDecO85: YamlDecoder[ManyInst409.O85.type] = YamlDecoder.derive[ManyInst409.O85.type]
  implicit val iDecO86: YamlDecoder[ManyInst409.O86.type] = YamlDecoder.derive[ManyInst409.O86.type]
  implicit val iDecO87: YamlDecoder[ManyInst409.O87.type] = YamlDecoder.derive[ManyInst409.O87.type]
  implicit val iDecO88: YamlDecoder[ManyInst409.O88.type] = YamlDecoder.derive[ManyInst409.O88.type]
  implicit val iDecO89: YamlDecoder[ManyInst409.O89.type] = YamlDecoder.derive[ManyInst409.O89.type]
  implicit val iDecO90: YamlDecoder[ManyInst409.O90.type] = YamlDecoder.derive[ManyInst409.O90.type]
  implicit val iDecO91: YamlDecoder[ManyInst409.O91.type] = YamlDecoder.derive[ManyInst409.O91.type]
  implicit val iDecO92: YamlDecoder[ManyInst409.O92.type] = YamlDecoder.derive[ManyInst409.O92.type]
  implicit val iDecO93: YamlDecoder[ManyInst409.O93.type] = YamlDecoder.derive[ManyInst409.O93.type]
  implicit val iDecO94: YamlDecoder[ManyInst409.O94.type] = YamlDecoder.derive[ManyInst409.O94.type]
  implicit val iDecO95: YamlDecoder[ManyInst409.O95.type] = YamlDecoder.derive[ManyInst409.O95.type]
  implicit val iDecO96: YamlDecoder[ManyInst409.O96.type] = YamlDecoder.derive[ManyInst409.O96.type]
  implicit val iDecO97: YamlDecoder[ManyInst409.O97.type] = YamlDecoder.derive[ManyInst409.O97.type]
  implicit val iDecO98: YamlDecoder[ManyInst409.O98.type] = YamlDecoder.derive[ManyInst409.O98.type]
  implicit val iDecO99: YamlDecoder[ManyInst409.O99.type] = YamlDecoder.derive[ManyInst409.O99.type]
  implicit val iDecO100: YamlDecoder[ManyInst409.O100.type] =
    YamlDecoder.derive[ManyInst409.O100.type]
  implicit val iDecO101: YamlDecoder[ManyInst409.O101.type] =
    YamlDecoder.derive[ManyInst409.O101.type]
  implicit val iDecO102: YamlDecoder[ManyInst409.O102.type] =
    YamlDecoder.derive[ManyInst409.O102.type]
  implicit val iDecO103: YamlDecoder[ManyInst409.O103.type] =
    YamlDecoder.derive[ManyInst409.O103.type]
  implicit val iDecO104: YamlDecoder[ManyInst409.O104.type] =
    YamlDecoder.derive[ManyInst409.O104.type]
  implicit val iDecO105: YamlDecoder[ManyInst409.O105.type] =
    YamlDecoder.derive[ManyInst409.O105.type]
  implicit val iDecO106: YamlDecoder[ManyInst409.O106.type] =
    YamlDecoder.derive[ManyInst409.O106.type]
  implicit val iDecO107: YamlDecoder[ManyInst409.O107.type] =
    YamlDecoder.derive[ManyInst409.O107.type]
  implicit val iDecO108: YamlDecoder[ManyInst409.O108.type] =
    YamlDecoder.derive[ManyInst409.O108.type]
  implicit val iDecO109: YamlDecoder[ManyInst409.O109.type] =
    YamlDecoder.derive[ManyInst409.O109.type]
  implicit val iDecO110: YamlDecoder[ManyInst409.O110.type] =
    YamlDecoder.derive[ManyInst409.O110.type]
  implicit val iDecO111: YamlDecoder[ManyInst409.O111.type] =
    YamlDecoder.derive[ManyInst409.O111.type]
  implicit val iDecO112: YamlDecoder[ManyInst409.O112.type] =
    YamlDecoder.derive[ManyInst409.O112.type]
  implicit val iDecO113: YamlDecoder[ManyInst409.O113.type] =
    YamlDecoder.derive[ManyInst409.O113.type]
  implicit val iDecO114: YamlDecoder[ManyInst409.O114.type] =
    YamlDecoder.derive[ManyInst409.O114.type]
  implicit val iDecO115: YamlDecoder[ManyInst409.O115.type] =
    YamlDecoder.derive[ManyInst409.O115.type]
  implicit val iDecO116: YamlDecoder[ManyInst409.O116.type] =
    YamlDecoder.derive[ManyInst409.O116.type]
  implicit val iDecO117: YamlDecoder[ManyInst409.O117.type] =
    YamlDecoder.derive[ManyInst409.O117.type]
  implicit val iDecO118: YamlDecoder[ManyInst409.O118.type] =
    YamlDecoder.derive[ManyInst409.O118.type]
  implicit val iDecO119: YamlDecoder[ManyInst409.O119.type] =
    YamlDecoder.derive[ManyInst409.O119.type]
  implicit val iDecO120: YamlDecoder[ManyInst409.O120.type] =
    YamlDecoder.derive[ManyInst409.O120.type]
  implicit val iDecO121: YamlDecoder[ManyInst409.O121.type] =
    YamlDecoder.derive[ManyInst409.O121.type]
  implicit val iDecO122: YamlDecoder[ManyInst409.O122.type] =
    YamlDecoder.derive[ManyInst409.O122.type]
  implicit val iDecO123: YamlDecoder[ManyInst409.O123.type] =
    YamlDecoder.derive[ManyInst409.O123.type]
  implicit val iDecO124: YamlDecoder[ManyInst409.O124.type] =
    YamlDecoder.derive[ManyInst409.O124.type]
  implicit val iDecO125: YamlDecoder[ManyInst409.O125.type] =
    YamlDecoder.derive[ManyInst409.O125.type]
  implicit val iDecO126: YamlDecoder[ManyInst409.O126.type] =
    YamlDecoder.derive[ManyInst409.O126.type]
  implicit val iDecO127: YamlDecoder[ManyInst409.O127.type] =
    YamlDecoder.derive[ManyInst409.O127.type]
  implicit val iDecO128: YamlDecoder[ManyInst409.O128.type] =
    YamlDecoder.derive[ManyInst409.O128.type]
  implicit val iDecO129: YamlDecoder[ManyInst409.O129.type] =
    YamlDecoder.derive[ManyInst409.O129.type]
  implicit val iDecO130: YamlDecoder[ManyInst409.O130.type] =
    YamlDecoder.derive[ManyInst409.O130.type]
  implicit val iDecO131: YamlDecoder[ManyInst409.O131.type] =
    YamlDecoder.derive[ManyInst409.O131.type]
  implicit val iDecO132: YamlDecoder[ManyInst409.O132.type] =
    YamlDecoder.derive[ManyInst409.O132.type]
  implicit val iDecO133: YamlDecoder[ManyInst409.O133.type] =
    YamlDecoder.derive[ManyInst409.O133.type]
  implicit val iDecO134: YamlDecoder[ManyInst409.O134.type] =
    YamlDecoder.derive[ManyInst409.O134.type]
  implicit val iDecO135: YamlDecoder[ManyInst409.O135.type] =
    YamlDecoder.derive[ManyInst409.O135.type]
  implicit val iDecO136: YamlDecoder[ManyInst409.O136.type] =
    YamlDecoder.derive[ManyInst409.O136.type]
  implicit val iDecO137: YamlDecoder[ManyInst409.O137.type] =
    YamlDecoder.derive[ManyInst409.O137.type]
  implicit val iDecO138: YamlDecoder[ManyInst409.O138.type] =
    YamlDecoder.derive[ManyInst409.O138.type]
  implicit val iDecO139: YamlDecoder[ManyInst409.O139.type] =
    YamlDecoder.derive[ManyInst409.O139.type]
  implicit val iDecO140: YamlDecoder[ManyInst409.O140.type] =
    YamlDecoder.derive[ManyInst409.O140.type]
  implicit val iDecO141: YamlDecoder[ManyInst409.O141.type] =
    YamlDecoder.derive[ManyInst409.O141.type]
  implicit val iDecO142: YamlDecoder[ManyInst409.O142.type] =
    YamlDecoder.derive[ManyInst409.O142.type]
  implicit val iDecO143: YamlDecoder[ManyInst409.O143.type] =
    YamlDecoder.derive[ManyInst409.O143.type]
  implicit val iDecO144: YamlDecoder[ManyInst409.O144.type] =
    YamlDecoder.derive[ManyInst409.O144.type]
  implicit val iDecO145: YamlDecoder[ManyInst409.O145.type] =
    YamlDecoder.derive[ManyInst409.O145.type]
  implicit val iDecO146: YamlDecoder[ManyInst409.O146.type] =
    YamlDecoder.derive[ManyInst409.O146.type]
  implicit val iDecO147: YamlDecoder[ManyInst409.O147.type] =
    YamlDecoder.derive[ManyInst409.O147.type]
  implicit val iDecO148: YamlDecoder[ManyInst409.O148.type] =
    YamlDecoder.derive[ManyInst409.O148.type]
  implicit val iDecO149: YamlDecoder[ManyInst409.O149.type] =
    YamlDecoder.derive[ManyInst409.O149.type]
  implicit val iDecO150: YamlDecoder[ManyInst409.O150.type] =
    YamlDecoder.derive[ManyInst409.O150.type]
  implicit val iDecO151: YamlDecoder[ManyInst409.O151.type] =
    YamlDecoder.derive[ManyInst409.O151.type]
  implicit val iDecO152: YamlDecoder[ManyInst409.O152.type] =
    YamlDecoder.derive[ManyInst409.O152.type]
  implicit val iDecO153: YamlDecoder[ManyInst409.O153.type] =
    YamlDecoder.derive[ManyInst409.O153.type]
  implicit val iDecO154: YamlDecoder[ManyInst409.O154.type] =
    YamlDecoder.derive[ManyInst409.O154.type]
  implicit val iDecO155: YamlDecoder[ManyInst409.O155.type] =
    YamlDecoder.derive[ManyInst409.O155.type]
  implicit val iDecO156: YamlDecoder[ManyInst409.O156.type] =
    YamlDecoder.derive[ManyInst409.O156.type]
  implicit val iDecO157: YamlDecoder[ManyInst409.O157.type] =
    YamlDecoder.derive[ManyInst409.O157.type]
  implicit val iDecO158: YamlDecoder[ManyInst409.O158.type] =
    YamlDecoder.derive[ManyInst409.O158.type]
  implicit val iDecO159: YamlDecoder[ManyInst409.O159.type] =
    YamlDecoder.derive[ManyInst409.O159.type]
  implicit val iDecO160: YamlDecoder[ManyInst409.O160.type] =
    YamlDecoder.derive[ManyInst409.O160.type]
  implicit val iDecO161: YamlDecoder[ManyInst409.O161.type] =
    YamlDecoder.derive[ManyInst409.O161.type]
  implicit val iDecO162: YamlDecoder[ManyInst409.O162.type] =
    YamlDecoder.derive[ManyInst409.O162.type]
  implicit val iDecO163: YamlDecoder[ManyInst409.O163.type] =
    YamlDecoder.derive[ManyInst409.O163.type]
  implicit val iDecO164: YamlDecoder[ManyInst409.O164.type] =
    YamlDecoder.derive[ManyInst409.O164.type]
  implicit val iDecO165: YamlDecoder[ManyInst409.O165.type] =
    YamlDecoder.derive[ManyInst409.O165.type]
  implicit val iDecO166: YamlDecoder[ManyInst409.O166.type] =
    YamlDecoder.derive[ManyInst409.O166.type]
  implicit val iDecO167: YamlDecoder[ManyInst409.O167.type] =
    YamlDecoder.derive[ManyInst409.O167.type]
  implicit val iDecO168: YamlDecoder[ManyInst409.O168.type] =
    YamlDecoder.derive[ManyInst409.O168.type]
  implicit val iDecO169: YamlDecoder[ManyInst409.O169.type] =
    YamlDecoder.derive[ManyInst409.O169.type]
  implicit val iDecO170: YamlDecoder[ManyInst409.O170.type] =
    YamlDecoder.derive[ManyInst409.O170.type]
  implicit val iDecO171: YamlDecoder[ManyInst409.O171.type] =
    YamlDecoder.derive[ManyInst409.O171.type]
  implicit val iDecO172: YamlDecoder[ManyInst409.O172.type] =
    YamlDecoder.derive[ManyInst409.O172.type]
  implicit val iDecO173: YamlDecoder[ManyInst409.O173.type] =
    YamlDecoder.derive[ManyInst409.O173.type]
  implicit val iDecO174: YamlDecoder[ManyInst409.O174.type] =
    YamlDecoder.derive[ManyInst409.O174.type]
  implicit val iDecO175: YamlDecoder[ManyInst409.O175.type] =
    YamlDecoder.derive[ManyInst409.O175.type]
  implicit val iDecO176: YamlDecoder[ManyInst409.O176.type] =
    YamlDecoder.derive[ManyInst409.O176.type]
  implicit val iDecO177: YamlDecoder[ManyInst409.O177.type] =
    YamlDecoder.derive[ManyInst409.O177.type]
  implicit val iDecO178: YamlDecoder[ManyInst409.O178.type] =
    YamlDecoder.derive[ManyInst409.O178.type]
  implicit val iDecO179: YamlDecoder[ManyInst409.O179.type] =
    YamlDecoder.derive[ManyInst409.O179.type]
  implicit val iDecO180: YamlDecoder[ManyInst409.O180.type] =
    YamlDecoder.derive[ManyInst409.O180.type]
  implicit val iDecO181: YamlDecoder[ManyInst409.O181.type] =
    YamlDecoder.derive[ManyInst409.O181.type]
  implicit val iDecO182: YamlDecoder[ManyInst409.O182.type] =
    YamlDecoder.derive[ManyInst409.O182.type]
  implicit val iDecO183: YamlDecoder[ManyInst409.O183.type] =
    YamlDecoder.derive[ManyInst409.O183.type]
  implicit val iDecO184: YamlDecoder[ManyInst409.O184.type] =
    YamlDecoder.derive[ManyInst409.O184.type]
  implicit val iDecO185: YamlDecoder[ManyInst409.O185.type] =
    YamlDecoder.derive[ManyInst409.O185.type]
  implicit val iDecO186: YamlDecoder[ManyInst409.O186.type] =
    YamlDecoder.derive[ManyInst409.O186.type]
  implicit val iDecO187: YamlDecoder[ManyInst409.O187.type] =
    YamlDecoder.derive[ManyInst409.O187.type]
  implicit val iDecO188: YamlDecoder[ManyInst409.O188.type] =
    YamlDecoder.derive[ManyInst409.O188.type]
  implicit val iDecO189: YamlDecoder[ManyInst409.O189.type] =
    YamlDecoder.derive[ManyInst409.O189.type]
  implicit val iDecO190: YamlDecoder[ManyInst409.O190.type] =
    YamlDecoder.derive[ManyInst409.O190.type]
  implicit val iDecO191: YamlDecoder[ManyInst409.O191.type] =
    YamlDecoder.derive[ManyInst409.O191.type]
  implicit val iDecO192: YamlDecoder[ManyInst409.O192.type] =
    YamlDecoder.derive[ManyInst409.O192.type]
  implicit val iDecO193: YamlDecoder[ManyInst409.O193.type] =
    YamlDecoder.derive[ManyInst409.O193.type]
  implicit val iDecO194: YamlDecoder[ManyInst409.O194.type] =
    YamlDecoder.derive[ManyInst409.O194.type]
  implicit val iDecO195: YamlDecoder[ManyInst409.O195.type] =
    YamlDecoder.derive[ManyInst409.O195.type]
  implicit val iDecO196: YamlDecoder[ManyInst409.O196.type] =
    YamlDecoder.derive[ManyInst409.O196.type]
  implicit val iDecO197: YamlDecoder[ManyInst409.O197.type] =
    YamlDecoder.derive[ManyInst409.O197.type]
  implicit val iDecO198: YamlDecoder[ManyInst409.O198.type] =
    YamlDecoder.derive[ManyInst409.O198.type]
  implicit val iDecO199: YamlDecoder[ManyInst409.O199.type] =
    YamlDecoder.derive[ManyInst409.O199.type]
  implicit val iDecO200: YamlDecoder[ManyInst409.O200.type] =
    YamlDecoder.derive[ManyInst409.O200.type]
  implicit val iDecO201: YamlDecoder[ManyInst409.O201.type] =
    YamlDecoder.derive[ManyInst409.O201.type]
  implicit val iDecO202: YamlDecoder[ManyInst409.O202.type] =
    YamlDecoder.derive[ManyInst409.O202.type]
  implicit val iDecO203: YamlDecoder[ManyInst409.O203.type] =
    YamlDecoder.derive[ManyInst409.O203.type]
  implicit val iDecO204: YamlDecoder[ManyInst409.O204.type] =
    YamlDecoder.derive[ManyInst409.O204.type]
  implicit val iDecO205: YamlDecoder[ManyInst409.O205.type] =
    YamlDecoder.derive[ManyInst409.O205.type]
  implicit val iDecO206: YamlDecoder[ManyInst409.O206.type] =
    YamlDecoder.derive[ManyInst409.O206.type]
  implicit val iDecO207: YamlDecoder[ManyInst409.O207.type] =
    YamlDecoder.derive[ManyInst409.O207.type]
  implicit val iDecO208: YamlDecoder[ManyInst409.O208.type] =
    YamlDecoder.derive[ManyInst409.O208.type]
  implicit val iDecO209: YamlDecoder[ManyInst409.O209.type] =
    YamlDecoder.derive[ManyInst409.O209.type]
  implicit val iDecO210: YamlDecoder[ManyInst409.O210.type] =
    YamlDecoder.derive[ManyInst409.O210.type]
  implicit val iDecO211: YamlDecoder[ManyInst409.O211.type] =
    YamlDecoder.derive[ManyInst409.O211.type]
  implicit val iDecO212: YamlDecoder[ManyInst409.O212.type] =
    YamlDecoder.derive[ManyInst409.O212.type]
  implicit val iDecO213: YamlDecoder[ManyInst409.O213.type] =
    YamlDecoder.derive[ManyInst409.O213.type]
  implicit val iDecO214: YamlDecoder[ManyInst409.O214.type] =
    YamlDecoder.derive[ManyInst409.O214.type]
  implicit val iDecO215: YamlDecoder[ManyInst409.O215.type] =
    YamlDecoder.derive[ManyInst409.O215.type]
  implicit val iDecO216: YamlDecoder[ManyInst409.O216.type] =
    YamlDecoder.derive[ManyInst409.O216.type]
  implicit val iDecO217: YamlDecoder[ManyInst409.O217.type] =
    YamlDecoder.derive[ManyInst409.O217.type]
  implicit val iDecO218: YamlDecoder[ManyInst409.O218.type] =
    YamlDecoder.derive[ManyInst409.O218.type]
  implicit val iDecO219: YamlDecoder[ManyInst409.O219.type] =
    YamlDecoder.derive[ManyInst409.O219.type]
  implicit val iDecO220: YamlDecoder[ManyInst409.O220.type] =
    YamlDecoder.derive[ManyInst409.O220.type]
  implicit val iDecO221: YamlDecoder[ManyInst409.O221.type] =
    YamlDecoder.derive[ManyInst409.O221.type]
  implicit val iDecO222: YamlDecoder[ManyInst409.O222.type] =
    YamlDecoder.derive[ManyInst409.O222.type]
  implicit val iDecO223: YamlDecoder[ManyInst409.O223.type] =
    YamlDecoder.derive[ManyInst409.O223.type]
  implicit val iDecO224: YamlDecoder[ManyInst409.O224.type] =
    YamlDecoder.derive[ManyInst409.O224.type]
  implicit val iDecO225: YamlDecoder[ManyInst409.O225.type] =
    YamlDecoder.derive[ManyInst409.O225.type]
  implicit val iDecO226: YamlDecoder[ManyInst409.O226.type] =
    YamlDecoder.derive[ManyInst409.O226.type]
  implicit val iDecO227: YamlDecoder[ManyInst409.O227.type] =
    YamlDecoder.derive[ManyInst409.O227.type]
  implicit val iDecO228: YamlDecoder[ManyInst409.O228.type] =
    YamlDecoder.derive[ManyInst409.O228.type]
  implicit val iDecO229: YamlDecoder[ManyInst409.O229.type] =
    YamlDecoder.derive[ManyInst409.O229.type]
  implicit val iDecO230: YamlDecoder[ManyInst409.O230.type] =
    YamlDecoder.derive[ManyInst409.O230.type]
  implicit val iDecO231: YamlDecoder[ManyInst409.O231.type] =
    YamlDecoder.derive[ManyInst409.O231.type]
  implicit val iDecO232: YamlDecoder[ManyInst409.O232.type] =
    YamlDecoder.derive[ManyInst409.O232.type]
  implicit val iDecO233: YamlDecoder[ManyInst409.O233.type] =
    YamlDecoder.derive[ManyInst409.O233.type]
  implicit val iDecO234: YamlDecoder[ManyInst409.O234.type] =
    YamlDecoder.derive[ManyInst409.O234.type]
  implicit val iDecO235: YamlDecoder[ManyInst409.O235.type] =
    YamlDecoder.derive[ManyInst409.O235.type]
  implicit val iDecO236: YamlDecoder[ManyInst409.O236.type] =
    YamlDecoder.derive[ManyInst409.O236.type]
  implicit val iDecO237: YamlDecoder[ManyInst409.O237.type] =
    YamlDecoder.derive[ManyInst409.O237.type]
  implicit val iDecO238: YamlDecoder[ManyInst409.O238.type] =
    YamlDecoder.derive[ManyInst409.O238.type]
  implicit val iDecO239: YamlDecoder[ManyInst409.O239.type] =
    YamlDecoder.derive[ManyInst409.O239.type]
  implicit val iDecO240: YamlDecoder[ManyInst409.O240.type] =
    YamlDecoder.derive[ManyInst409.O240.type]
  implicit val iDecO241: YamlDecoder[ManyInst409.O241.type] =
    YamlDecoder.derive[ManyInst409.O241.type]
  implicit val iDecO242: YamlDecoder[ManyInst409.O242.type] =
    YamlDecoder.derive[ManyInst409.O242.type]
  implicit val iDecO243: YamlDecoder[ManyInst409.O243.type] =
    YamlDecoder.derive[ManyInst409.O243.type]
  implicit val iDecO244: YamlDecoder[ManyInst409.O244.type] =
    YamlDecoder.derive[ManyInst409.O244.type]
  implicit val iDecO245: YamlDecoder[ManyInst409.O245.type] =
    YamlDecoder.derive[ManyInst409.O245.type]
  implicit val iDecO246: YamlDecoder[ManyInst409.O246.type] =
    YamlDecoder.derive[ManyInst409.O246.type]
  implicit val iDecO247: YamlDecoder[ManyInst409.O247.type] =
    YamlDecoder.derive[ManyInst409.O247.type]
  implicit val iDecO248: YamlDecoder[ManyInst409.O248.type] =
    YamlDecoder.derive[ManyInst409.O248.type]
  implicit val iDecO249: YamlDecoder[ManyInst409.O249.type] =
    YamlDecoder.derive[ManyInst409.O249.type]
  implicit val iDecO250: YamlDecoder[ManyInst409.O250.type] =
    YamlDecoder.derive[ManyInst409.O250.type]
  implicit val iDecO251: YamlDecoder[ManyInst409.O251.type] =
    YamlDecoder.derive[ManyInst409.O251.type]
}
