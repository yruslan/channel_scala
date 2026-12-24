/*
 * Copyright (c) 2020 Ruslan Yushchenko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.yruslan.channel

import org.scalatest.concurrent.Eventually
import org.scalatest.time.{Millis, Seconds, Span}
import org.scalatest.wordspec.AnyWordSpec

import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.{Callable, CountDownLatch, FutureTask, TimeUnit}
import scala.util.control.NonFatal
import scala.concurrent.Await
import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.duration.Duration

class TimeChannelsSuite extends AnyWordSpec with Eventually {
  implicit override val patienceConfig: PatienceConfig = PatienceConfig(
    timeout = Span(2, Seconds),
    interval = Span(10, Millis)
  )
  "ticker" should {
    "generate a ticker that ticks until closed" in {
      val ticker = TimeChannels.ticker(Duration(10, TimeUnit.MILLISECONDS))

      var tickCount = 0

      eventually {
        ticker.recv()
        tickCount += 1
        assert(tickCount >= 1)
      }

      eventually {
        ticker.recv()
        tickCount += 1
        assert(tickCount >= 2)
      }

      ticker.close()
      ticker.tryRecv()
      assert(ticker.isClosed)
    }

    "generate a ticker that ticks until closed timing guarantee" in {
      val start = Instant.now()

      val ticker = TimeChannels.ticker(Duration(10, TimeUnit.MILLISECONDS))

      ticker.recv()
      val middle = Instant.now()
      ticker.recv()
      val finish = Instant.now()
      ticker.close()

      assert(java.time.Duration.between(start, middle).toMillis >= 10L)
      assert(java.time.Duration.between(start, middle).toMillis <= 500L)
      assert(java.time.Duration.between(middle, finish).toMillis >= 10L)
      assert(java.time.Duration.between(middle, finish).toMillis <= 500L)
    }

    "not throw in the thread that processes ticks when the ticker is closed" in {
      val ticker = TimeChannels.ticker(Duration(50, TimeUnit.MILLISECONDS))
      val firstTick = new CountDownLatch(1)
      val failure = new AtomicReference[Throwable](null)

      val consumer = TestUtils.createThread {
        try {
          ticker.foreach(_ => firstTick.countDown())
        } catch {
          case NonFatal(ex) => failure.set(ex)
        }
      }
      consumer.start()

      // Make sure the consumer is actually processing ticks before closing
      assert(firstTick.await(2, TimeUnit.SECONDS))

      ticker.close()

      consumer.join(2000L)

      assert(!consumer.isAlive, "The consumer thread should finish after the ticker is closed")
      assert(failure.get() == null, s"The consumer thread threw: ${failure.get()}")
    }

    "close immediately without waiting for ticks" in {
      val ticker = TimeChannels.ticker(Duration(10, TimeUnit.MILLISECONDS))

      ticker.close()

      eventually {
        assert(ticker.isClosed)
      }
    }

    "close with an undelivered value should be non-blocking" in {
      class ObservableSyncChannel extends SyncChannel[Int] {
        def hasPendingValue: Boolean = {
          lock.lock()
          try syncValue.nonEmpty
          finally lock.unlock()
        }
      }

      val channel = new ObservableSyncChannel

      val sendTask = new FutureTask[Unit](new Callable[Unit] {
        override def call(): Unit = channel.send(42)
      })
      val closeTask = new FutureTask[Unit](new Callable[Unit] {
        override def call(): Unit = channel.close()
      })

      val sender = new Thread(sendTask, "test-sender")
      val closer = new Thread(closeTask, "test-closer")
      sender.setDaemon(true)
      closer.setDaemon(true)

      try {
        sender.start()
        eventually {
          assert(channel.hasPendingValue)
        }

        closer.start()
        closeTask.get(2, TimeUnit.SECONDS)
        sendTask.get(2, TimeUnit.SECONDS)
        assert(!channel.isClosed)
        val r = channel.recv()
        assert(channel.isClosed)
        assert(r == 42)
      } finally {
        closeTask.cancel(true)
        sendTask.cancel(true)
        closer.join(1000)
        sender.join(1000)
      }
    }
  }

  "after" should {
    "generate a single shot read channel" in {
      val after = TimeChannels.after(Duration(10, TimeUnit.MILLISECONDS))

      var received = false
      eventually {
        after.recv()
        received = true
        assert(received)
      }

      eventually {
        assert(after.isClosed)
      }
    }

    "generate a single shot read channel timing guarantee" in {
      val start = Instant.now()
      val after = TimeChannels.after(Duration(10, TimeUnit.MILLISECONDS))
      after.recv()
      val finish = Instant.now()

      assert(java.time.Duration.between(start, finish).toMillis >= 10L)
      assert(after.isClosed)
    }
  }
}
