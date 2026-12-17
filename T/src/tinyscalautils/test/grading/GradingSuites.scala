package tinyscalautils.test.grading

import tinyscalautils.test.tagobjects.Points

/** A class to combine multiple grading suites. This is a grade-aware replacement for
  * `org.scalatest.Suites`.
  *
  * @since 1.3
  */
open class GradingSuites private (
    explicitTotalWeight: Option[Points],
    override val nestedSuites: IndexedSeq[GradingSuite]
) extends GradingSuite:

   /** Creates a combined suite with an explicit nonnegative integer weight. */
   def this(weight: Points)(suites: GradingSuite*) = this(Some(weight), suites.toIndexedSeq)

   /** Creates a combined suite whose weight is the sum of its nested suites' weights. */
   def this(suites: GradingSuite*) = this(None, suites.toIndexedSeq)

   val grader: Grader = Graders()

   private class Graders extends Grader:
      private def graders   = nestedSuites.map(_.grader)
      private def sumWeight = graders.map(_.totalWeight).sum

      def totalWeight: Int = explicitTotalWeight.fold(sumWeight)(_.value)

      def testCount: Int = graders.map(_.testCount).sum

      def failureCount: Int = graders.map(_.failureCount).sum

      def grade: Double =
         sumWeight match
            case 0     => 1.0
            case total => graders.map(g => g.grade * g.totalWeight).sum / total
end GradingSuites
