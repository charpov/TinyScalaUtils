package tinyscalautils.test.tagobjects

import org.scalatest.Tag

/** A tag that represents the absence of a tag. This is used so tags can be present conditionally.
  *
  * @since 1.1
  */
object NoTag extends Tag("tinyscalautils.test.tags.NoTag")

extension (tag: Tag)
   /** Includes the tag only when the condition is true. */
   def when(condition: Boolean): tag.type | NoTag.type = if condition then tag else NoTag

   /** Includes the tag only when the condition is false. */
   def unless(condition: Boolean): tag.type | NoTag.type = if condition then NoTag else tag
