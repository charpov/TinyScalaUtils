package tinyscalautils.test.grading

import org.scalactic.source.Position
import org.scalatest.*
import tinyscalautils.test.mixins.{ NoStackOverflowError, Reporting, TestTimeouts }
import tinyscalautils.test.tagobjects.{ Async, Fail, Points }
import tinyscalautils.threads.Executors.global
import tinyscalautils.threads.runAsync

/** Setup for a grading run.
  *
  * This trait sets a default test timeout of 1 second (override `defaultTimeout` to customize it),
  * interprets `Timeout` and `NoTimeout` tags, catches `StackOverflowError`, detects a `Fail` tag to
  * fail a test manually, fails all tests in the `failed` set from the config map, and relies on
  * `Async` tags to run tests in separate (interruptible) threads.
  *
  * The trait also counts passing and failing tests into a grade. Ignored tests are ignored (i.e.,
  * not passed or failed and do not affect the grade).
  *
  * Tests can have an optional weight, specified as follows:
  * {{{
  *    test("this is a test", 2.points) {...}
  * }}}
  *
  * or
  *
  * {{{
  *    test("this is a test", 2.pts) {...}
  * }}}
  *
  * or
  *
  * {{{
  *    test("this is a test", Points(2)) {...}
  * }}}
  *
  * or
  *
  * {{{
  *    test("this is a test [2 points]") {...}
  * }}}
  *
  * or
  *
  * {{{
  *    test("a big test [2pts]") {...}
  * }}}
  *
  * or ...
  *
  * When not specified, a test's weight is 1. The suite's weight defaults to the sum of its tests'
  * weights; an explicit suite weight, such as `Grading(20.points)`, rescales the suite in its
  * parent group. Zero weights are allowed and do not prevent tests from running.
  *
  * @see
  *   [[tinyscalautils.lang.StackOverflowException]]
  * @see
  *   [[tinyscalautils.test.mixins.TestTimeouts]]
  * @see
  *   [[tinyscalautils.test.tagobjects.Timeout]]
  * @see
  *   [[tinyscalautils.test.tagobjects.Async]]
  * @see
  *   [[tinyscalautils.test.tagobjects.Fail]]
  *
  * @since 1.0
  */
trait Grading(weight: Points = null)
    extends GradingSuite,
      Reporting,
      BeforeAndAfterAll,
      TestTimeouts,
      NoStackOverflowError:
   self: TestSuite =>

   protected val reporter: Grader & Reporter = WeightedGrader(Option(weight).map(_.value), self)

   def grader: Grader = reporter

   private def shouldFail(testName: String, failed: Set[String]): Boolean =
      failed.exists:
         case s""""$str"""" => testName == str
         case regex         => regex.r.matches(testName)

   abstract override def withFixture(test: NoArgTest): Outcome =
      val failed = test.configMap.getWithDefault[Set[String]]("failed", Set.empty)
      if shouldFail(test.name, failed) then Failed("test name in 'failed' set")
      else if test.tags.isEmpty then super.withFixture(test) // no tag (fast path)
      else
         val failTags = test.tags.filter(_.startsWith(Fail.name))
         if failTags.size > 1 then Canceled(s"""conflicting tags: ${failTags.mkString(", ")}""")
         else if failTags.nonEmpty then // Fail tag
            val failTag = failTags.head
            Fail.regex.findFirstMatchIn(failTag) match
               case None    => Canceled(s"'$failTag' is not a valid tag")
               case Some(m) =>
                  val message = m.group(1)
                  if message eq null then Failed() else Failed(message)
         else if test.tags.contains(Async.name) then // Async tag
            val newTest =
               new NoArgTest:
                  def apply(): Outcome = runAsync(test.apply())(using global)

                  val configMap: ConfigMap       = test.configMap
                  val name: String               = test.name
                  val scopes: IndexedSeq[String] = test.scopes
                  val text: String               = test.text
                  val tags: Set[String]          = test.tags
                  val pos: Option[Position]      = test.pos
            super.withFixture(newTest)
         else super.withFixture(test) // other tags
end Grading
