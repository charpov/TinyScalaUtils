package tinyscalautils.assertions

import org.scalatest.funsuite.AnyFunSuite

class RequirementsSuite extends AnyFunSuite:

   test("require basic"):
      require(true)
      val ex = intercept[IllegalArgumentException](require(false))
      assert(ex.getMessage eq null)

   test("require lazy message 1"):
      var count  = 0
      def incr() =
         count += 1
         count

      require(count == 0, s"${incr()}")
      assert(count == 0)

      val ex = intercept[IllegalArgumentException](require(count == 1, s"${incr()}"))
      assert(count == 1)
      assert(ex.getMessage == "1")

   test("require lazy message 2"):
      var count  = 0
      def incr() =
         count += 1
         count

      require(count == 0, "%d%d", incr(), incr())
      assert(count == 0)

      val ex = intercept[IllegalArgumentException](require(count == 1, "%d%d", incr(), incr()))
      assert(count == 2)
      assert(ex.getMessage == "12")

   test("requiring preserves values and has null messages without an explicit message"):
      val obj = Object()
      assert(obj.requiring(true) eq obj)
      assert(obj.requiring(_ eq obj) eq obj)
      assert(3.requiring(_ > 0) == 3)
      val booleanFailure   = intercept[IllegalArgumentException](obj.requiring(false))
      val predicateFailure = intercept[IllegalArgumentException](obj.requiring(_ => false))
      assert(booleanFailure.getMessage eq null)
      assert(predicateFailure.getMessage eq null)

   test("requiring evaluates its receiver and Boolean condition once, in order"):
      var events = Vector.empty[String]
      def value =
         events :+= "value"
         3
      def condition =
         events :+= "condition"
         true
      assert(value.requiring(condition) == 3)
      assert(events == Vector("value", "condition"))

   test("requiring evaluates its receiver and predicate once, in order"):
      var events = Vector.empty[String]
      def value =
         events :+= "value"
         3
      def predicate(n: Int): Boolean =
         events :+= "predicate"
         n > 0
      assert(value.requiring(predicate) == 3)
      assert(events == Vector("value", "predicate"))

   test("requiring messages and formatting arguments are lazy for both condition forms"):
      for usePredicate <- Seq(false, true) do
         var events = Vector.empty[String]
         def message =
            events :+= "message"
            "%s:%s"
         def argument(name: String) =
            events :+= name
            name
         val result =
            if usePredicate then 3.requiring(_ > 0, message, argument("first"), argument("second"))
            else 3.requiring(true, message, argument("first"), argument("second"))
         assert(result == 3)
         assert(events.isEmpty)
         val ex = intercept[IllegalArgumentException]:
            if usePredicate then 3.requiring(_ < 0, message, argument("first"), argument("second"))
            else 3.requiring(false, message, argument("first"), argument("second"))
         assert(ex.getMessage == "first:second")
         assert(events == Vector("message", "first", "second"))

   test("requireState basic"):
      requireState(true)
      val ex = intercept[IllegalStateException](requireState(false))
      assert(ex.getMessage eq null)

   test("requireState lazy message 1"):
      var count  = 0
      def incr() =
         count += 1
         count

      requireState(count == 0, s"${incr()}")
      assert(count == 0)

      val ex = intercept[IllegalStateException](requireState(count == 1, s"${incr()}"))
      assert(count == 1)
      assert(ex.getMessage == "1")

   test("requireState lazy message 2"):
      var count  = 0
      def incr() =
         count += 1
         count

      requireState(count == 0, "%d%d", incr(), incr())
      assert(count == 0)

      val ex = intercept[IllegalStateException](requireState(count == 1, "%d%d", incr(), incr()))
      assert(count == 2)
      assert(ex.getMessage == "12")

   test("requireElement basic"):
      requireElement(true)
      val ex = intercept[NoSuchElementException](requireElement(false))
      assert(ex.getMessage eq null)

   test("requireElement lazy message 1"):
      var count  = 0
      def incr() =
         count += 1
         count

      requireState(count == 0, s"${incr()}")
      assert(count == 0)

      val ex = intercept[NoSuchElementException](requireElement(count == 1, s"${incr()}"))
      assert(count == 1)
      assert(ex.getMessage == "1")

   test("requireElement lazy message 2"):
      var count  = 0
      def incr() =
         count += 1
         count

      requireElement(count == 0, "%d%d", incr(), incr())
      assert(count == 0)

      val ex = intercept[NoSuchElementException](requireElement(count == 1, "%d%d", incr(), incr()))
      assert(count == 2)
      assert(ex.getMessage == "12")
