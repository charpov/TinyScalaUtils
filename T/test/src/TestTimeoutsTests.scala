import org.scalatest.concurrent.{ ThreadSignaler, TimeLimits }
import org.scalactic.Prettifier
import org.scalatest.events.{ Event, TestCanceled, TestFailed }
import org.scalatest.enablers.Timed
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.time.{ Seconds, Span }
import org.scalatest.{ Args, BeforeAndAfterEach, Suite, Tag }
import tinyscalautils.test.grading.Grading
import tinyscalautils.test.mixins.TestTimeouts
import tinyscalautils.test.tagobjects.Points.points
import tinyscalautils.test.tagobjects.{ NoTag, NoTimeout, Timeout, unless, when }

import java.util.concurrent.{ Semaphore, TimeUnit }
import scala.collection.mutable.ArrayBuffer

class TestTimeoutsTests extends AnyFunSuite:
   private def run(suite: Suite): Vector[Event] =
      val events = ArrayBuffer.empty[Event]
      suite.run(None, Args(event => { events += event; () })).waitUntilCompleted()
      events.toVector

   test("default, locally named timeout tags, and unrelated tags"):
      class Tests extends AnyFunSuite with TestTimeouts:
         override def defaultTimeout = 0.5
         def slow: Tag               = Timeout(2.0)
         lazy val verySlow: Tag      = Timeout(3.0)

         test("default") { assert(timeLimit == Span(0.5, Seconds)) }
         test("unrelated", NoTag, 2.points, org.scalatest.tagobjects.Slow):
            assert(timeLimit == Span(0.5, Seconds))
         test("slow", slow) { assert(timeLimit == Span(2.0, Seconds)) }
         test("very slow", verySlow) { assert(timeLimit == Span(3.0, Seconds)) }
         test("same timeout twice", Timeout(2.0), Timeout(2.0)):
            assert(timeLimit == Span(2.0, Seconds))
         test("unlimited", NoTimeout, 2.points) { assert(timeLimit == Span.Max) }
      assert(Tests().run(None, silent).succeeds())

   test("timeouts interrupt the runner thread and still fail when interruption is caught"):
      val runner = Thread.currentThread()
      val order  = ArrayBuffer.empty[String]
      class Tests extends AnyFunSuite with BeforeAndAfterEach with TestTimeouts:
         override def defaultTimeout    = 0.1
         override def afterEach(): Unit = { order += "cleanup"; () }
         test("blocked"):
            assert(Thread.currentThread().eq(runner))
            try Semaphore(0).tryAcquire(3, TimeUnit.SECONDS)
            catch case _: InterruptedException => order += "interrupted"
            order += "body completed"
      val events = run(Tests())
      assert(events.count(_.isInstanceOf[TestFailed]) == 1)
      assert(order.toVector == Vector("interrupted", "body completed", "cleanup"))

   test("conflicting timeout tags cancel tests without running their bodies"):
      class Tests extends AnyFunSuite with TestTimeouts:
         var executed = false
         test("two timeouts", Timeout(1.0), Timeout(2.0)) { executed = true }
         test("timeout and unlimited", Timeout(1.0), NoTimeout) { executed = true }
      val suite    = Tests()
      val canceled = run(suite).collect { case event: TestCanceled => event }
      assert(canceled.size == 2)
      assert(
        canceled.map(event => event.testName -> event.message).toMap == Map(
          "two timeouts"          -> "conflicting timeout tags: 1.0 second, 2.0 seconds",
          "timeout and unlimited" -> "conflicting timeout tags: 1.0 second, NoTimeout"
        )
      )
      assert(!suite.executed)

   test("invalid suite defaults cancel tests and Timeout rejects invalid values"):
      class Tests(seconds: Double) extends AnyFunSuite with TestTimeouts:
         override def defaultTimeout = seconds
         test("invalid")(fail("body should not run"))
      for seconds <- Seq(0.0, -1.0, Double.NaN, Double.PositiveInfinity, Double.NegativeInfinity) do
         val canceled = run(Tests(seconds)).collect { case event: TestCanceled => event }
         assert(canceled.size == 1)
         assertThrows[IllegalArgumentException](Timeout(seconds))

   test("NoTimeout annotations"):
      @tinyscalautils.test.tags.NoTimeout
      class Annotated extends AnyFunSuite with TestTimeouts:
         override def defaultTimeout = 0.001
         test("unlimited") { assert(timeLimit == Span.Max) }
      assert(Annotated().run(None, silent).succeeds())

   test("sample suites stay untimed and grading subclasses can override named tags"):
      class Samples extends AnyFunSuite:
         def slow: Tag = Timeout(0.01)
         test("sample", slow) { Thread.sleep(60) }
      class Graded extends Samples with Grading:
         override def defaultTimeout = 0.001
         override def slow: Tag      = Timeout(1.0)
      assert(Samples().run(None, silent).succeeds())
      assert(Graded().run(None, silent).succeeds())

   test("explicit ScalaTest failAfter is usable in a plain sample suite"):
      var interrupted = false
      class Samples extends AnyFunSuite:
         test("scoped"):
            TimeLimits.failAfter(Span(0.1, Seconds)) {
               try
                  Semaphore(0).tryAcquire(3, TimeUnit.SECONDS)
                  ()
               catch case _: InterruptedException => interrupted = true
            }(using ThreadSignaler, Prettifier.default, summon[Timed[Unit]])
      assert(run(Samples()).exists(_.isInstanceOf[TestFailed]))
      assert(interrupted)

   test("conditional tags"):
      val timeout = Timeout(2.0)
      assert(timeout.when(true).eq(timeout.unless(false)))
      assert(timeout.when(false).eq(timeout.unless(true)))
