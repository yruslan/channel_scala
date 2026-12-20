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

trait ChannelLike {
  def isClosed: Boolean

  /** Returns the number of elements in the channel that are not yet received. */
  def length: Int

  /**
   * Returns the capacity of the channel in terms of how many elements can be buffered.
   * Synchronous channels always returns 0 because no elements can be buffered.
   */
  def capacity: Int
}
