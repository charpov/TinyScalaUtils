package tinyscalautils.assertions

import java.util.NoSuchElementException

/** Checks if an object is null.
  *
  * @throws IllegalArgumentException
  *   if the object is `null`.
  *
  * @return
  *   the object itself.
  *
  * @since 1.0
  */
inline def checkNonNull(obj: AnyRef): obj.type =
   if obj eq null then throw IllegalArgumentException("no nulls") else obj

/** Simple argument assertion, with message.
  *
  * @throws IllegalArgumentException
  *   if the requirement is not satisfied.
  *
  * Messages are created lazily, either as:
  *
  * {{{require(cond, s"\$variable should be \$value")}}}
  *
  * or:
  *
  * {{{require(cond, "%s should be %s", variable, value)}}}
  *
  * The message string cannot be `null`.
  *
  * @since 1.0
  */
inline def require(condition: Boolean, inline message: String, inline args: Any*): Unit =
   if !condition then throw IllegalArgumentException(message.format(args*))

/** Simple argument assertion.
  *
  * @throws IllegalArgumentException
  *   if the requirement is not satisfied.
  *
  * Message in the exception is `null`.
  *
  * @since 1.0
  */
inline def require(condition: Boolean): Unit =
   if !condition then throw IllegalArgumentException()

extension [A](value: A)
   /** Checks a condition and returns the original value.
     *
     * @throws IllegalArgumentException
     *   if the condition is false. The exception message is `null`.
     *
     * @since 2.0
     */
   inline def requiring(condition: Boolean): value.type =
      require(condition)
      value

   /** Checks a condition and returns the original value. The message and its formatting arguments
     * are evaluated only on failure, as with [[require]].
     *
     * @throws IllegalArgumentException
     *   if the condition is false.
     *
     * @since 2.0
     */
   inline def requiring(condition: Boolean, inline message: String, inline args: Any*): value.type =
      require(condition, message, args*)
      value

   /** Checks a predicate on the value and returns the original value. The receiver is evaluated
     * once, and the predicate is called once.
     *
     * @throws IllegalArgumentException
     *   if the predicate returns false. The exception message is `null`.
     *
     * @since 2.0
     */
   inline def requiring(inline predicate: A => Boolean): value.type =
      require(predicate(value))
      value

   /** Checks a predicate on the value and returns the original value. The message and its
     * formatting arguments are evaluated only on failure, as with [[require]].
     *
     * @throws IllegalArgumentException
     *   if the predicate returns false.
     *
     * @since 2.0
     */
   inline def requiring(
       inline predicate: A => Boolean,
       inline message: String,
       inline args: Any*
   ): value.type =
      require(predicate(value), message, args*)
      value

/** Simple state assertion, with message.
  *
  * @throws java.lang.IllegalStateException
  *   if the requirement is not satisfied.
  *
  * Messages are created lazily, either as:
  *
  * {{{require(cond, s"\$variable should be \$value")}}}
  *
  * or:
  *
  * {{{require(cond, "%s should be %s", variable, value)}}}
  *
  * The message string cannot be `null`.
  *
  * @since 1.0
  */
inline def requireState(condition: Boolean, inline message: String, inline args: Any*): Unit =
   if !condition then throw IllegalStateException(message.format(args*))

/** Simple state assertion.
  *
  * @throws java.lang.IllegalStateException
  *   if the requirement is not satisfied.
  *
  * Message in the exception is `null`.
  *
  * @since 1.0
  */
inline def requireState(condition: Boolean): Unit =
   if !condition then throw IllegalStateException()

/** Simple element existence assertion, with message.
  *
  * @throws java.util.NoSuchElementException
  *   if the requirement is not satisfied.
  *
  * Messages are created lazily, either as:
  *
  * {{{requireElement(cond, s"\$variable should be \$value")}}}
  *
  * or:
  *
  * {{{requireElement(cond, "%s should be %s", variable, value)}}}
  *
  * The message string cannot be `null`.
  *
  * @since 1.10
  */
inline def requireElement(condition: Boolean, inline message: String, inline args: Any*): Unit =
   if !condition then throw NoSuchElementException(message.format(args*))

/** Simple element existence assertion.
  *
  * @throws java.util.NoSuchElementException
  *   if the requirement is not satisfied.
  *
  * Message in the exception is `null`.
  *
  * @since 1.10
  */
inline def requireElement(condition: Boolean): Unit =
   if !condition then throw NoSuchElementException()
