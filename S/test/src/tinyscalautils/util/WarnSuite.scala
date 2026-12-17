package tinyscalautils.util

import org.scalatest.funsuite.AnyFunSuite

import java.util.logging.{ Handler, Level, Logger, LogRecord }
import scala.collection.mutable.ArrayBuffer

class WarnSuite extends AnyFunSuite:
   private def captureLogger(): (Logger, ArrayBuffer[LogRecord]) =
      val records = ArrayBuffer.empty[LogRecord]
      val logger  = Logger.getAnonymousLogger()
      logger.setUseParentHandlers(false)
      logger.setLevel(Level.ALL)
      logger.addHandler(new Handler:
         def publish(record: LogRecord): Unit = { records += record; () }
         def flush(): Unit                   = ()
         def close(): Unit                   = ()
      )
      (logger, records)

   test("warn uses the given logger and evaluates messages only when enabled"):
      val (logger, records) = captureLogger()
      given Logger = logger
      var evaluations = 0
      def message =
         evaluations += 1
         "warning message"

      warn(message)
      assert(evaluations == 1)
      assert(records.map(_.getMessage).toVector == Vector("warning message"))
      assert(records.forall(_.getLevel == Level.WARNING))

      logger.setLevel(Level.OFF)
      warn(message)
      assert(evaluations == 1)
      assert(records.size == 1)

   test("warning preserves identity, evaluates its receiver once, and keeps messages lazy"):
      val (logger, records) = captureLogger()
      given Logger = logger
      val obj = Object()
      var events = Vector.empty[String]
      def receiver =
         events :+= "receiver"
         obj
      def message =
         events :+= "message"
         "warning message"

      assert(receiver.warning(message) eq obj)
      assert(events == Vector("receiver", "message"))
      assert(records.map(_.getMessage).toVector == Vector("warning message"))
      val same: obj.type = obj.warning("same value")
      assert(same eq obj)

      logger.setLevel(Level.OFF)
      events = Vector.empty
      assert(receiver.warning(message) eq obj)
      assert(events == Vector("receiver"))
      assert(records.size == 2)
