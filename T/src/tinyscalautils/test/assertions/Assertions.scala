package tinyscalautils.test.assertions

import munit.{Compare, Location}
import munit.diff.DiffOptions
import scala.util.DynamicVariable

private[test] object Diagnostics:
   val grading = new DynamicVariable(false)

// Imported in plain MUnit suites; existing same/subtype comparisons keep their usual meaning.
given convertedCompare: [A, B] => (conversion: Conversion[B, A],
    unrelated1: scala.util.NotGiven[B <:< A],
    unrelated2: scala.util.NotGiven[A <:< B]) => Compare[A, B]:
   def isEqual(actual: A, expected: B): Boolean = actual == conversion(expected)

trait Assertions extends munit.Assertions:
   protected def useDiffs: Boolean = !Diagnostics.grading.value

   override def assertEquals[A, B](actual: A, expected: B, clue: => Any = "values are not equal")(
       using Location, Compare[A, B], DiffOptions
   ): Unit =
      if !useDiffs then
         if !summon[Compare[A, B]].isEqual(actual, expected) then fail("values are not equal")
      else super.assertEquals(actual, expected, clue)

   def assertEquals[A, B](actual: A)(expected: B)(using Location, Compare[A, B], DiffOptions): Unit =
      assertEquals(actual, expected)

   def assertResult[A, B](expected: A)(actual: => B)(using Location, Compare[A, B], DiffOptions): Unit =
      // Compare in the expected type, converting the computed result when necessary.
      val value = actual
      val compare = summon[Compare[A, B]]
      val reversed = new Compare[B, A]:
         def isEqual(actual: B, expected: A): Boolean = compare.isEqual(expected, actual)
      assertEquals(value, expected)(using summon[Location], reversed, summon[DiffOptions])

   def assertSameElements[A](actual: Seq[A], expected: Seq[A])(using Location): Unit =
      assert(actual.lengthCompare(expected) == 0, "not the same number of elements")
      assert(actual.diff(expected).isEmpty, "unexpected elements")

   def assertInOrder[A: Ordering](values: Seq[A])(using Location): Unit =
      val it = values.iterator
      if it.hasNext then
         var previous = it.next()
         while it.hasNext do
            val next = it.next()
            assert(summon[Ordering[A]].lteq(previous, next), "out of order")
            previous = next

object Assertions extends Assertions

export Assertions.{assertEquals, assertResult, assertSameElements, assertInOrder}
