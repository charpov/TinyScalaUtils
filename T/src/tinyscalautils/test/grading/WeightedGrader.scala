package tinyscalautils.test.grading

import org.scalatest.*
import org.scalatest.events.*
import tinyscalautils.test.grading.WeightedGrader.weightRegex
import tinyscalautils.test.logger
import tinyscalautils.test.tagobjects.Points
import tinyscalautils.util.warning

/** A test reporter that counts passing and failing tests into a grade. */
private class WeightedGrader(explicitTotalWeight: Option[Int], suite: Suite)
    extends Grader, Reporter:
   private var sumWeight, sumPassed = 0
   private var tests                = 0
   private var failures             = 0

   private def weightsOfName(name: String): Seq[Int] =
      weightRegex.findAllMatchIn(name).flatMap(_.group(1).toIntOption).toSeq

   // Must be lazy to wait for test registration to complete before first use.
   private lazy val points =
      suite.tags
         .map: (name, tags) =>
            name -> tags.toSeq.collect:
               case s"$tagName($w)" if tagName == Points.name => w.toInt
         .withDefaultValue(Seq())

   private def weightOf(name: String): Int =
      points(name) ++ weightsOfName(name) match
         case Seq(w) => w
         case Seq()  => 1
         case _      => 1.warning(s"multiple point values set for test '$name'; all ignored")

   /** The weighted fraction of passing tests; empty or zero-weight runs have a grade of one. */
   def grade: Double = if sumWeight == 0 then 1.0 else sumPassed.toDouble / sumWeight

   /** Total weight.  By default, this is the sum of the weights of all the tests. */
   def totalWeight: Int = explicitTotalWeight.getOrElse(sumWeight)

   def testCount: Int = tests

   def failureCount: Int = failures

   /** Processes an event.
     *
     * `TestSucceeded` and `TestFailed` are used to keep track of the grade. Other events are
     * ignored.
     * @see
     *   [[org.scalatest.events.Event]]
     */
   def apply(event: Event): Unit =
      event match
         case e: TestSucceeded => recordTest(e.testName, successful = true)
         case e: TestFailed    => recordTest(e.testName, successful = false)
         case _                => () // do nothing

   private def recordTest(name: String, successful: Boolean) =
      val w = weightOf(name)
      tests += 1
      sumWeight += w
      if successful then sumPassed += w else failures += 1
end WeightedGrader

/** Companion object. */
private object WeightedGrader:
   private val weightRegex =
      val pointNames = "pt|pts|point|points|Pt|Pts|Point|Points"
      raw"""\[\s*(\d+)\s*($pointNames)\s*]""".r
