package tinyscalautils.util

import java.util.logging.Logger

/** Logs a warning using the given logger. The message is evaluated only if warnings are enabled.
  *
  * @since 2.0
  */
inline def warn(inline message: String)(using logger: Logger): Unit =
   logger.warning(() => message)

extension [A](value: A)
   /** Logs a warning and returns the original value. The receiver is evaluated once, and the
     * message is evaluated only if warnings are enabled on the given logger.
     *
     * @since 2.0
     */
   inline def warning(inline message: String)(using Logger): value.type =
      warn(message)
      value
