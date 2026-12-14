package tinyscalautils.test.grading

import java.nio.file.{Files, Path}
import java.util.regex.Pattern
import scala.jdk.CollectionConverters.*
import scala.util.DynamicVariable

final class FailedTests private (rules: List[String => Boolean]):
   def apply(name: String): Boolean = rules.exists(_(name))

object FailedTests:
   val empty: FailedTests = new FailedTests(Nil)
   private[test] val active = new DynamicVariable(empty)

   def apply(lines: Iterable[String]): FailedTests =
      val rules = lines.iterator.map(_.trim).filter(s => s.nonEmpty && !s.startsWith("#")).map:
         case s"\"$literal\"" => (name: String) => name == literal
         case regex =>
            val pattern = Pattern.compile(regex)
            (name: String) => pattern.matcher(name).matches()
      new FailedTests(rules.toList)

   def fromFile(path: Path = Path.of("failed_tests.txt")): FailedTests =
      if Files.notExists(path) then empty else apply(Files.readAllLines(path).asScala)
