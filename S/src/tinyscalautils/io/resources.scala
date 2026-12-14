package tinyscalautils.io

import java.io.{ Closeable, IOException, InputStream }
import java.net.{ URI, URL }
import java.nio.file.{ Files, Path }
import java.util.MissingResourceException
import java.util.zip.{ Deflater, GZIPInputStream, GZIPOutputStream }
import scala.collection.IterableFactory
import scala.io.Source
import scala.util.Using
import scala.util.control.NonFatal

/** A read-only classpath resource, optionally backed by a fallback URI. Constructing a resource
  * performs no IO; each read opens it anew. Resource names follow `Class.getResource`: a leading
  * slash selects an absolute name, otherwise the name is relative to the owner's package.
  *
  * @since 2.0
  */
final class Resource private[io] (owner: AnyRef, name: String, fallback: Option[URI]):
   private[io] def open(): InputStream =
      val local = Option(owner.getClass.getResource(name)).orElse:
         Option.unless(name.endsWith(".gz"))(name + ".gz")
            .flatMap(n => Option(owner.getClass.getResource(n)))
      local match
         case Some(url) => openResourceURL(url)
         case None =>
            fallback match
               case None => throw MissingResourceException("resource not found", "file", name)
               case Some(base) =>
                  def url(n: String) = base.resolve(n.dropWhile(_ == '/')).toURL
                  if name.endsWith(".gz") then openResourceURL(url(name))
                  else
                     try openResourceURL(url(name + ".gz"))
                     catch case _: IOException => openResourceURL(url(name))

object Resource:
   /** Reads UTF-8 text, decompressing gzip resources automatically. */
   given Input[Resource] = r => InputStreamIsInput.source(r.open())

/** A filesystem resource. Reads and writes use the exact path, decompressing or compressing data
  * when its filename ends with `.gz`. Text is UTF-8. Constructing a resource performs no IO;
  * existing files are replaced only when writing. Parent directories must already exist.
  *
  * @since 2.0
  */
final class FileResource private[io] (val path: Path)

object FileResource:
   given Input[FileResource] = r =>
      val stream = Files.newInputStream(r.path)
      val input =
         if r.path.toString.endsWith(".gz") then wrapResourceStream(stream)(GZIPInputStream(_))
         else stream
      InputStreamIsInput.source(input)

   given Output[FileResource] = r =>
      val stream = Files.newOutputStream(r.path)
      if r.path.toString.endsWith(".gz") then
         wrapResourceStream(stream): out =>
            new GZIPOutputStream(out):
               `def`.setLevel(Deflater.BEST_COMPRESSION)
      else stream

extension (owner: AnyRef)
   /** Describes a classpath resource. Reading tries `name` followed by `name.gz`, unless the name
     * already ends in `.gz`, and decompresses gzip data. Missing resources fail when read.
     *
     * @since 2.0
     */
   def resource(name: String): Resource = new Resource(owner, name, None)

   /** Describes a classpath resource with an absolute fallback URI. Reading first searches the
     * classpath as above. If absent, the fallback is searched for `name.gz` and then `name`.
     * Explicit `.gz` names are tried only once. Names are relative to the fallback URI even when
     * they start with a slash. Gzip data is decompressed automatically.
     *
     * @since 2.0
     */
   def resource(fallback: URI)(name: String): Resource =
      require(fallback.isAbsolute, "fallback URI must be absolute")
      new Resource(owner, name, Some(fallback))

/** Describes a filesystem resource for reading or writing. The `.gz` suffix selects gzip
  * decompression or best-level compression; other paths use plain data.
  *
  * @since 2.0
  */
def resource(path: Path): FileResource = new FileResource(path)

private def openResourceURL(url: URL): InputStream =
   val stream = url.openStream()
   if url.getPath.endsWith(".gz") then wrapResourceStream(stream)(GZIPInputStream(_)) else stream

// A gzip constructor can fail after the underlying file or URL stream has already been opened.
private def wrapResourceStream[A <: Closeable, B](stream: A)(wrap: A => B): B =
   try wrap(stream)
   catch
      case NonFatal(error) =>
         try stream.close()
         catch case NonFatal(closingError) => error.addSuppressed(closingError)
         throw error

@deprecated("use readAll instead", since = "1.3")
def parseURL[A, C[_]](
    url: URL,
    parser: String => IterableOnce[A],
    factory: IterableFactory[C] = List
): C[A] = Using.resource(Source.fromURL(url))(_.getLines().flatMap(parser).to(factory))
