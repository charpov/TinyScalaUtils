package tinyscalautils.test.grading

import org.scalactic.{ Prettifier, SizeLimit }
import tinyscalautils.test.text.{ TruncatingPrettifier, noAnalysis }

/** Default prettifier for grading tests. */
def gradingPrettifier: Prettifier =
   TruncatingPrettifier(Prettifier.truncateAt(SizeLimit(32)), 256).noAnalysis
