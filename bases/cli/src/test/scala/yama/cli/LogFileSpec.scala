package yama.cli

import cats.effect.IO
import ch.qos.logback.core.util.FileSize
import munit.CatsEffectSuite
import org.slf4j.LoggerFactory

import java.nio.file.{Files, Path}
import scala.concurrent.duration.Duration
import scala.jdk.CollectionConverters.*

class LogFileSpec extends CatsEffectSuite:

  test("defaults: 50MB, 5 files; blank variables count as unset") {
    assertEquals(LogFile.settings(Map.empty), Right(LogFile.Settings(FileSize.valueOf("50MB"), 5)))
    assertEquals(LogFile.settings(Map(LogFile.MaxSizeEnv -> " ", LogFile.MaxFilesEnv -> "")), Right(LogFile.Settings(FileSize.valueOf("50MB"), 5)))
  }

  test("both limits come from the environment") {
    val s = LogFile.settings(Map(LogFile.MaxSizeEnv -> "10 kb", LogFile.MaxFilesEnv -> "3"))
    assertEquals(s, Right(LogFile.Settings(FileSize.valueOf("10KB"), 3)))
    assertEquals(LogFile.settings(Map(LogFile.MaxSizeEnv -> "1048576")).map(_.maxSize.getSize), Right(1048576L))
  }

  test("values that do not parse are errors that name the variable") {
    for bad <- List(Map(LogFile.MaxSizeEnv -> "lots"), Map(LogFile.MaxSizeEnv -> "0"), Map(LogFile.MaxFilesEnv -> "1"),
        Map(LogFile.MaxFilesEnv -> "22"), Map(LogFile.MaxFilesEnv -> "five"))
    do assert(LogFile.settings(bad).left.exists(_.startsWith(bad.head._1)), bad)
  }

  test("rolls by size, keeps at most maxFiles files and strips ANSI colours") {
    val dir    = Files.createTempDirectory("yama-logs")
    val logger = LoggerFactory.getLogger("yama.test")
    LogFile.install[IO](dir, LogFile.Settings(FileSize.valueOf("1KB"), 3, checkEvery = Duration.Zero)).use { file =>
      IO.blocking((1 to 200).foreach(i => logger.info(s"\u001b[32mline $i\u001b[0m " + "x" * 40))).as(file)
    }.map { file =>
      val names = Files.list(dir).iterator.asScala.map(_.getFileName.toString).toList.sorted
      assertEquals(file, Some(dir.resolve("yama.log")))
      assertEquals(names, List("yama.1.log", "yama.2.log", "yama.log"))
      val live = Files.readString(dir.resolve("yama.log"))
      assert(live.contains("line 200 "), live)
      assert(!live.contains("\u001b"), "ANSI codes are stripped")
      assert(Files.size(dir.resolve("yama.1.log")) <= 2 * 1024, "a rolled file is close to the size limit")
    }
  }

  test("released: later lines no longer reach the file") {
    val dir    = Files.createTempDirectory("yama-logs")
    val logger = LoggerFactory.getLogger("yama.test")
    LogFile.install[IO](dir, LogFile.Settings(FileSize.valueOf("1MB"), 2)).use_ >> IO.blocking {
      logger.info("after release")
      assert(!Files.readString(dir.resolve("yama.log")).contains("after release"))
    }
  }
