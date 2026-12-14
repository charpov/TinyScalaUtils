package tinyscalautils.test.grading

import munit.{MUnitRunner, Tag}
import org.junit.runner.Description
import org.junit.runner.notification.{Failure, RunListener, RunNotifier}
import tinyscalautils.test.tagobjects.Points
import tinyscalautils.test.assertions.Diagnostics

case class Score(earned: Double = 0.0, possible: Double = 0.0,
                 tests: Int = 0, failures: Int = 0, skipped: Int = 0):
   def fraction: Double = if possible == 0.0 then 1.0 else earned / possible
   def successful: Boolean = failures == 0

case class Report(name: String, weight: Double, score: Score, children: Seq[Report] = Nil)

trait GradingNode:
   def name: String
   def tags: Set[Tag]
   def tag(value: Tag): GradingNode = this match
      case tagged: Tagged => tagged.copy(tags = tags + value)
      case _              => Tagged(this, tags + value)

private case class Tagged(node: GradingNode, tags: Set[Tag]) extends GradingNode:
   def name: String = node.name

open class GradingSuites(val suites: GradingNode*) extends GradingNode:
   def name: String = getClass.getSimpleName.stripSuffix("$")
   def tags: Set[Tag] = Set.empty

object Grader:
   def run(node: GradingNode, failed: FailedTests = FailedTests.fromFile(),
           output: String => Unit = _ => ()): Report =
      FailedTests.active.withValue(failed):
         val weight = Points.weight(node.tags)
         node match
            case tagged: Tagged => run(tagged.node, failed, output).copy(weight = weight)
            case group: GradingSuites =>
               val children = group.suites.map(run(_, failed, output))
               val score = children.foldLeft(Score()): (sum, child) =>
                  val s = child.score
                  val w = if s.tests == 0 then 0.0 else child.weight
                  Score(sum.earned + w * s.fraction, sum.possible + w,
                    sum.tests + s.tests, sum.failures + s.failures, sum.skipped + s.skipped)
               Report(group.name, weight, score, children)
            case suite: Grading =>
               val weights = suite.munitTests().map(t => t.name -> Points.weight(t.tags)).toMap
               var score = Score()
               var failedTest = false
               var skippedTest = false
               var ignoredTest = false
               val listener = new RunListener:
                  override def testStarted(test: Description): Unit =
                     failedTest = false
                     skippedTest = false
                     ignoredTest = false
                  override def testFailure(failure: Failure): Unit =
                     failedTest = true
                     val error = failure.getException
                     val message = Option(error.getMessage).fold("")(_.take(500))
                     output(s"${suite.name}.${failure.getDescription.getMethodName}: ${error.getClass.getSimpleName}: $message")
                  override def testAssumptionFailure(failure: Failure): Unit = skippedTest = true
                  override def testIgnored(test: Description): Unit =
                     ignoredTest = true
                     score = score.copy(skipped = score.skipped + 1)
                  override def testFinished(test: Description): Unit =
                     if ignoredTest then ()
                     else if skippedTest then score = score.copy(skipped = score.skipped + 1)
                     else
                        val w = weights.getOrElse(test.getMethodName, 1.0)
                        score = Score(score.earned + (if failedTest then 0.0 else w),
                          score.possible + w, score.tests + 1,
                          score.failures + (if failedTest then 1 else 0), score.skipped)
               val notifier = RunNotifier()
               notifier.addListener(listener)
               Diagnostics.grading.withValue(true):
                  MUnitRunner(suite.getClass, suite).run(notifier)
               Report(suite.name, weight, score)
