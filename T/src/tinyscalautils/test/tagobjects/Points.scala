package tinyscalautils.test.tagobjects

import scala.language.adhocExtensions
import munit.Tag

final class Points(val amount: Double) extends Tag(s"tiny.points($amount)"):
   require(amount >= 0.0 && amount.isFinite, "points must be finite and nonnegative")

object Points:
   extension (value: Double) def points: Points = Points(value)
   extension (value: Int) def points: Points = Points(value.toDouble)

   private[test] def weight(tags: Set[Tag]): Double =
      tags.collect { case p: Points => p.amount }.toList match
         case Nil       => 1.0
         case n :: Nil  => n
         case _         => throw IllegalArgumentException("conflicting point tags")
