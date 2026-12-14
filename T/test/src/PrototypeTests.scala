import munit.{FunSuite, Tag}
import tinyscalautils.test.assertions.{Assertions, given}
import tinyscalautils.test.grading.*
import tinyscalautils.test.tagobjects.{NoTimeout, Timeout}
import tinyscalautils.test.tagobjects.Points.*
import tinyscalautils.test.threads.{failAfter, TimeoutException}
import java.nio.file.Files
import java.util.concurrent.Semaphore
import scala.concurrent.Future

class PrototypeTests extends FunSuite:
   private def run(suite: GradingNode): Score = Grader.run(suite, FailedTests.empty).score

   test("default and named timeouts interrupt and reuse the runner thread"):
      val thread = Thread.currentThread()
      var after = false
      var cleanup = 0
      abstract class Samples extends FunSuite:
         def slow: Tag = Timeout(0.04)
         test("default") { assert(Thread.currentThread() eq thread); Semaphore(0).acquire() }
         test("tagged".tag(slow)) { Semaphore(0).acquire() }
         test("after") { assert(!Thread.currentThread().isInterrupted); after = true }
         override def afterEach(context: AfterEach): Unit =
            assert(!Thread.currentThread().isInterrupted)
            cleanup += 1
      abstract class Tests extends Samples with Grading:
         override def defaultTimeout = 0.03
      val score = run(new Tests() {})
      assertEquals(score.failures, 2)
      assertEquals(cleanup, 3)
      assert(after)

   test("NoTimeout and inherited lazy/def tags"):
      abstract class Samples extends FunSuite:
         def slow: Tag = Timeout(0.001)
         test("slow".tag(slow)) { Thread.sleep(15) }
         test("unlimited".tag(NoTimeout)) { Thread.sleep(15) }
      abstract class Tests extends Samples with Grading:
         override lazy val slow: Tag = Timeout(0.2)
         override def defaultTimeout = 0.001
      assertEquals(run(new Tests() {}).failures, 0)

   test("conflicting timeouts fail without running body"):
      var ran = false
      abstract class Tests extends Grading:
         test("conflict".tag(Timeout(1)).tag(NoTimeout)) { ran = true }
      assertEquals(run(new Tests() {}).failures, 1)
      assert(!ran)
      for n <- List(0.0, -1.0, Double.NaN) do intercept[IllegalArgumentException](Timeout(n))

   test("failAfter works in plain MUnit, overrides thrown failure and clears interrupt"):
      intercept[TimeoutException]:
         failAfter(0.01):
            try Semaphore(0).acquire()
            catch case _: InterruptedException => throw IllegalStateException("ignored")
      assert(!Thread.currentThread().isInterrupted)
      assertEquals(failAfter(1)(42), 42)
      intercept[TimeoutException]:
         failAfter(0.01):
            try Semaphore(0).acquire()
            catch case _: InterruptedException => ()

   test("nested deadlines and pre-existing interruption"):
      intercept[TimeoutException]:
         failAfter(0.02)(failAfter(1)(Semaphore(0).acquire()))
      intercept[TimeoutException]:
         failAfter(1)(failAfter(0.01)(Semaphore(0).acquire()))
      assert(!Thread.currentThread().isInterrupted)
      Thread.currentThread().interrupt()
      try failAfter(1)(assert(Thread.currentThread().isInterrupted))
      finally Thread.interrupted()

   test("completed timeouts cannot interrupt subsequent tests"):
      for _ <- 1 to 150 do
         intercept[TimeoutException](failAfter(0.001)(Semaphore(0).acquire()))
         failAfter(0.1)(Thread.sleep(1))
         assert(!Thread.currentThread().isInterrupted)
      for _ <- 1 to 20 do
         failAfter(0.002)(())
         Thread.sleep(4)
         assert(!Thread.currentThread().isInterrupted)

   test("StackOverflowError is a failed test and does not abort suite"):
      var next = false
      abstract class Tests extends Grading:
         def recurse(n: Int): Int = 1 + recurse(n + 1)
         test("overflow") { recurse(0) }
         test("after") { next = true }
      assertEquals(run(new Tests() {}).failures, 1)
      assert(next)

   test("weighted tests, zero-point failures, ignored and assumed tests"):
      abstract class Tests extends Grading:
         test("pass".tag(2.points)) {}
         test("fail".tag(3.points)) { fail("bad") }
         test("zero".tag(0.points)) { fail("bad") }
         test("ignored".ignore.tag(100.points)) { fail("must not run") }
         test("skipped".tag(100.points)) { assume(false) }
         test("pending".pending.tag(100.points)) { () }
      val score = run(new Tests() {})
      assertEquals(score.earned, 2.0)
      assertEquals(score.possible, 5.0)
      assertEquals(score.tests, 3)
      assertEquals(score.failures, 2)
      assertEquals(score.skipped, 3)

   test("fractional weights, defaults and invalid point values"):
      abstract class Tests extends Grading:
         test("pass".tag(0.5.points)) {}
         test("fail") { fail("bad") }
      val report = Grader.run(new Tests() {}.tag(2.5.points), FailedTests.empty)
      assertEquals(report.weight, 2.5)
      assertEquals(report.score.earned, 0.5)
      assertEquals(report.score.possible, 1.5)
      for n <- List(-1.0, Double.NaN, Double.PositiveInfinity) do
         intercept[IllegalArgumentException](n.points)
      intercept[IllegalArgumentException]:
         Grader.run(new Tests() {}.tag(2.points).tag(3.points), FailedTests.empty)

   test("weighted groups, parameterized instances, names and repeat runs"):
      abstract class Tests(val pass: Boolean) extends Grading:
         override def name = s"Tests($pass)"
         test("result") { assert(pass) }
      val group = GradingSuites(new Tests(true) {}.tag(3.points), new Tests(false) {}.tag(1.points))
      for _ <- 1 to 2 do
         val report = Grader.run(group, FailedTests.empty)
         assertEquals(report.score.fraction, 0.75)
         assertEquals(report.children.map(_.name), Seq("Tests(true)", "Tests(false)"))
      val nested = GradingSuites(group.tag(2.points), new Tests(true) {}.tag(2.points))
      assertEquals(run(nested).fraction, 0.875)

   test("failures file supports exact strings, full regexes, comments and missing file"):
      val path = Files.createTempFile("tiny-failed", ".txt")
      try
         Files.writeString(path, "# comment\n\n\"literal (test)\"\nprefix.*\n")
         val rules = FailedTests.fromFile(path)
         var calls = 0
         abstract class Tests extends Grading:
            test("literal (test)") { calls += 1 }
            test("prefix name") { calls += 1 }
            test("other") { calls += 1 }
         val report = Grader.run(new Tests() {}, rules)
         assertEquals(calls, 1)
         assertEquals(report.score.failures, 2)
         assert(!rules("not prefix name"))
      finally Files.delete(path)
      assert(!FailedTests.fromFile(path)("anything"))
      intercept[java.util.regex.PatternSyntaxException](FailedTests(List("[")))

   test("setup/cleanup failures are reflected in grade; user beforeAll survives"):
      var setup = false
      abstract class Tests extends Grading:
         override def beforeAll(): Unit = setup = true
         override def afterEach(context: AfterEach): Unit = fail("cleanup")
         test("pass") { assert(setup) }
      assertEquals(run(new Tests() {}).failures, 1)
      abstract class Broken extends Grading:
         override def beforeAll(): Unit = fail("setup")
         test("unreachable") { fail("body") }
      assert(!run(new Broken() {}).successful)

   test("MUnit Future completion is awaited under the interrupting timeout"):
      abstract class Tests extends Grading:
         test("done") { Future.successful(42) }
         test("stuck") { scala.concurrent.Promise[Unit]().future }
         override def defaultTimeout = 0.02
      assertEquals(run(new Tests() {}).failures, 1)

   test("conversion-aware comparison in a plain MUnit suite"):
      case class Word(value: String)
      given Conversion[String, Word] = Word(_)
      assertEquals(Word("abc"), "abc")
      assertEquals(List(1), Seq(1))
      assertEquals(Option(1), Some(1))

   test("curried assertions evaluate once and convert in the correct direction"):
      case class Word(value: String)
      given Conversion[String, Word] = Word(_)
      val a = new Assertions {}
      var count = 0
      a.assertEquals(Word("abc"))("abc")
      a.assertResult(Word("abc")) { count += 1; "abc" }
      assertEquals(count, 1)
      assert(compileErrors("a.assertEquals(Word(\"abc\"))(42)").nonEmpty)
      val ex = intercept[munit.ComparisonFailException](a.assertResult(1)(2))
      assert(ex.getMessage.contains("Obtained"))
      assertEquals(ex.obtained, 2)
      assertEquals(ex.expected, 1)

   test("grading bypasses formatting, including standalone helpers"):
      class Huge:
         override def toString = throw AssertionError("must not print")
      val x = Huge()
      val y = Huge()
      abstract class Tests extends Grading:
         test("member") { assertEquals(x, y) }
         test("helper") { tinyscalautils.test.assertions.assertEquals(x)(y) }
      val report = Grader.run(new Tests() {}, FailedTests.empty)
      assertEquals(report.score.failures, 2)
      // A pool created before grading does not inherit the runner's dynamic variables.
      val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
      try
         pool.submit(new Runnable { def run(): Unit = () }).get()
         given scala.concurrent.ExecutionContext = scala.concurrent.ExecutionContext.fromExecutor(pool)
         abstract class AsyncTests extends Grading:
            test("future") { Future { assertEquals(x, y) } }
         val messages = scala.collection.mutable.ArrayBuffer.empty[String]
         Grader.run(new AsyncTests() {}, FailedTests.empty, messages += _)
         assert(messages.exists(_.contains("FailException")))
         assert(!messages.exists(_.contains("AssertionError")))
      finally pool.shutdownNow()
      val a = new Assertions {}
      val ex = intercept[munit.ComparisonFailException](a.assertEquals(1, 2))
      assert(ex.getMessage.contains("Diff"))
