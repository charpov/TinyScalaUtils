package tinyscalautils.test.tagobjects

import scala.language.adhocExtensions
import munit.Tag

class Timeout(val seconds: Double) extends Tag(s"tiny.timeout($seconds)"):
   require(seconds > 0.0, "timeout must be positive")

object NoTimeout extends Timeout(Double.PositiveInfinity)
