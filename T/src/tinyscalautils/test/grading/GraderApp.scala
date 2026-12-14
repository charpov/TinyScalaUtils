package tinyscalautils.test.grading

open class GraderApp(suites: GradingNode):
   def main(args: Array[String]): Unit =
      val report = Grader.run(suites, output = println)
      def printReport(r: Report, indent: String): Unit =
         val s = r.score
         val possible = if indent.isEmpty && r.children.nonEmpty then s.possible else r.weight
         println(f"$indent${r.name}: ${s.fraction * possible}%.2f / $possible%.2f (${s.tests} tests, ${s.failures} failures, ${s.skipped} skipped)")
         r.children.foreach(printReport(_, indent + "  "))
      printReport(report, "")
      // Student-created threads may remain alive after tests finish.
      System.exit(if report.score.successful then 0 else 1)
