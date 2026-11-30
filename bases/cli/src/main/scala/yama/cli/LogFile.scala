package yama.cli

import cats.effect.{Resource, Sync}
import cats.syntax.all.*
import ch.qos.logback.classic.encoder.PatternLayoutEncoder
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.{Logger as LogbackLogger, LoggerContext}
import ch.qos.logback.core.rolling.{FixedWindowRollingPolicy, RollingFileAppender, SizeBasedTriggeringPolicy}
import ch.qos.logback.core.util.{Duration, FileSize}
import org.slf4j.{Logger as Slf4jLogger, LoggerFactory}

import java.nio.file.{Files, Path}
import scala.concurrent.duration.*
import scala.util.Try

/** The log file: `<config-dir>/logs/yama.log`, next to the console log.
  *
  * Rolled by size: when `yama.log` passes `$YAMA_LOG_MAX_SIZE` (default 50MB) it becomes `yama.1.log`, the older
  * ones shift up, and the oldest is deleted, so at most `$YAMA_LOG_MAX_FILES` (default 5) files exist, the live
  * one included. Added in code, not in logback.xml, because the config dir is known only after the CLI is parsed.
  */
object LogFile:
  val MaxSizeEnv      = "YAMA_LOG_MAX_SIZE"
  val MaxFilesEnv     = "YAMA_LOG_MAX_FILES"
  val DefaultMaxSize  = FileSize.valueOf("50MB")
  val DefaultMaxFiles = 5
  /** logback's fixed window keeps at most 20 rolled files, plus the live one. */
  val MaxFilesLimit = 21
  val FileName      = "yama.log"

  /** `checkEvery`: how often the size is looked at (logback's own default is 60s, long enough to overshoot the limit
    * on a busy run); not configurable from the environment.
    */
  final case class Settings(maxSize: FileSize, maxFiles: Int, checkEvery: FiniteDuration = 1.second)

  /** Blank or unset variables fall back to the defaults; a value that does not parse is an error, not a silent default. */
  def settings(env: Map[String, String]): Either[String, Settings] =
    def read(name: String) = env.get(name).map(_.trim).filter(_.nonEmpty)
    val size = read(MaxSizeEnv).fold(DefaultMaxSize.asRight[String]) { raw =>
      Try(FileSize.valueOf(raw)).toOption
        .filter(_.getSize > 0)
        .toRight(s"$MaxSizeEnv='$raw': expected a size such as 50MB, 512KB, 1GB or a number of bytes")
    }
    val files = read(MaxFilesEnv).fold(DefaultMaxFiles.asRight[String]) { raw =>
      raw.toIntOption
        .filter(n => n >= 2 && n <= MaxFilesLimit)
        .toRight(s"$MaxFilesEnv='$raw': expected a whole number from 2 to $MaxFilesLimit (the live file included)")
    }
    (size, files).mapN((size, files) => Settings(size, files))

  /** Attaches the rolling file appender to the root logger, and flushes and detaches it on release. A no-op (`None`)
    * when slf4j is not bound to logback.
    */
  def install[F[_]: Sync](dir: Path, settings: Settings): Resource[F, Option[Path]] =
    Resource
      .make(Sync[F].blocking(attach(dir, settings)))(installed => Sync[F].blocking(installed.foreach(detach)))
      .map(_.map(_._2.getFile).map(Path.of(_)))

  private def attach(dir: Path, settings: Settings): Option[(LogbackLogger, RollingFileAppender[ILoggingEvent])] =
    LoggerFactory.getILoggerFactory match
      case context: LoggerContext =>
        Files.createDirectories(dir)
        val file     = dir.resolve(FileName).toString
        val appender = RollingFileAppender[ILoggingEvent]()
        appender.setContext(context)
        appender.setName("FILE")
        appender.setFile(file)

        val rolling = FixedWindowRollingPolicy()
        rolling.setContext(context)
        rolling.setParent(appender)
        rolling.setFileNamePattern(dir.resolve("yama.%i.log").toString)
        rolling.setMinIndex(1)
        rolling.setMaxIndex(settings.maxFiles - 1)
        rolling.start()

        val trigger = SizeBasedTriggeringPolicy[ILoggingEvent]()
        trigger.setContext(context)
        trigger.setMaxFileSize(settings.maxSize)
        trigger.setCheckIncrement(Duration.buildByMilliseconds(settings.checkEvery.toMillis.toDouble))
        trigger.start()

        val encoder = PatternLayoutEncoder()
        encoder.setContext(context)
        // the console messages carry ANSI colours; the file gets them stripped
        encoder.setPattern("""%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level %logger{24} - %replace(%msg){'\x1B\[[0-9;]*m', ''}%n""")
        encoder.start()

        appender.setRollingPolicy(rolling)
        appender.setTriggeringPolicy(trigger)
        appender.setEncoder(encoder)
        appender.start()

        val root = context.getLogger(Slf4jLogger.ROOT_LOGGER_NAME)
        root.addAppender(appender)
        Some(root -> appender)
      case _ => None

  private def detach(root: LogbackLogger, appender: RollingFileAppender[ILoggingEvent]): Unit =
    root.detachAppender(appender)
    appender.stop()
