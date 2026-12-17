import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.BeforeAndAfterAll
import tinyscalautils.test.grading.{ Grading, GradingSuites }
import tinyscalautils.test.tagobjects.Points
import tinyscalautils.test.tagobjects.Points.{ point, points, pt, pts }

class GradingWeightsTests extends AnyFunSuite:
   private class Weighted(weight: Points = null) extends AnyFunSuite with Grading(weight):
      test("default") {}
      test("weighted failure", 3.points)(fail())
      test("zero-weight failure", 0.point)(fail())
      ignore("ignored", 100.points)(fail())
      test("canceled", 100.points)(cancel())

   test("default suite weight sums executed test weights, including integer name weights"):
      val suite = Weighted()
      assert(!suite.run(None, silent).succeeds())
      assert(suite.grader.totalWeight == 4)
      assert(suite.grader.grade == 0.25)
      assert(suite.grader.testCount == 3)
      assert(suite.grader.failureCount == 2)
      class Named extends AnyFunSuite with Grading:
         test("passed [2 points]") {}
         test("failed [3pts]")(fail())
      val named = Named()
      named.run(None, silent).waitUntilCompleted()
      assert(named.grader.totalWeight == 5)
      assert(named.grader.grade == 0.4)

   test("explicit suite weights rescale the suite and distinguish zero from omitted"):
      val scaled = Weighted(20.points)
      val zero   = Weighted(0.point)
      for suite <- Seq(scaled, zero) do
         assert(!suite.run(None, silent).succeeds())
         assert(suite.grader.grade == 0.25)
      assert(scaled.grader.totalWeight == 20)
      assert(zero.grader.totalWeight == 0)

   test("nested groups support explicit weights and remain current before and after execution"):
      val weighted = Weighted()
      class Passing extends AnyFunSuite with Grading:
         test("pass", 2.points) {}
      val passing = Passing()
      val group   = GradingSuites(weighted, passing)
      val scaled  = GradingSuites(12.points)(group)
      val zero    = GradingSuites(0.point)(scaled)
      assert(group.grader.totalWeight == 0)
      assert(group.grader.grade == 1.0)
      assert(scaled.grader.totalWeight == 12)
      group.run(None, silent).waitUntilCompleted()
      assert(group.grader.totalWeight == 6)
      assert(group.grader.grade == 0.5)
      assert(group.grader.testCount == 4)
      assert(group.grader.failureCount == 2)
      assert(scaled.grader.grade == 0.5)
      assert(zero.grader.totalWeight == 0)
      assert(zero.grader.grade == 0.5)

   test("zero-weight failures run without affecting sibling suites"):
      val zero = Weighted(0.point)
      class Passing extends AnyFunSuite with Grading(2.points):
         test("pass") {}
      val group = GradingSuites(zero, Passing())
      group.run(None, silent).waitUntilCompleted()
      assert(group.grader.totalWeight == 2)
      assert(group.grader.grade == 1.0)
      assert(group.grader.failureCount == 2)

   test("empty and entirely zero-weight grading remains finite"):
      class Zero extends AnyFunSuite with Grading:
         test("failed", 0.point)(fail())
      val suite = Zero()
      assert(!suite.run(None, silent).succeeds())
      assert(suite.grader.grade == 1.0)
      assert(suite.grader.totalWeight == 0)
      assert(GradingSuites(suite).grader.grade == 1.0)
      assert(GradingSuites().grader.grade == 1.0)

   test("user beforeAll methods do not suppress point accounting"):
      class Samples extends AnyFunSuite with BeforeAndAfterAll:
         var initialized                = false
         override def beforeAll(): Unit = { initialized = true }
         test("setup", 3.points) { assert(initialized) }
      class Graded extends Samples with Grading
      val suite = Graded()
      assert(suite.run(None, silent).succeeds())
      assert(suite.grader.totalWeight == 3)

   test("Grading still supplies beforeAll and afterAll hooks"):
      class Tests extends AnyFunSuite with Grading:
         var initialized                = false
         var cleaned                    = false
         override def beforeAll(): Unit = { initialized = true }
         override def afterAll(): Unit  = { cleaned = true }
         test("setup", 2.points) { assert(initialized) }
      val suite = Tests()
      assert(suite.run(None, silent).succeeds())
      assert(suite.cleaned)
      assert(suite.grader.totalWeight == 2)

   test("integer point API and singular forms"):
      assert(0.point.value == 0)
      assert(1.point.value == 1)
      assert(0.pt.value == 0)
      assert(1.pt.value == 1)
      assert(2.points.value == 2)
      assert(2.pts.value == 2)
      assertThrows[IllegalArgumentException](Points(-1))
      assertDoesNotCompile("Points(1.5)")
      assertDoesNotCompile("0.points")
      assertDoesNotCompile("1.points")
      assertDoesNotCompile("2.point")
      assertDoesNotCompile("class Invalid extends AnyFunSuite with Grading(20)")
