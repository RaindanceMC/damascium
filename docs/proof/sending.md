# Sending: why every player still gets the same bytes in the same order

Code in `sending/`, mixins in `mixin/sending/`. All of this is for servers, those without a screen as well as the one inside of the game.

**What Minecraft does.** Each connection belongs to one event loop, a thread that works through a queue. The server thread gives it one task for each packet: "write this". During a tick these tasks do not send anything yet,
Minecraft collects what they write and sends it with one more task at the end of the tick ("flush"). Each task that arrives while the loop sleeps wakes it up, which is a call into the operating system. With 50 players who
see each other move that happens up to 2,500 times per tick.

**Theorem 1 (`Outbox`).** *Each loop runs the same tasks of a connection in an order that Minecraft could have had too, and nothing reaches a player after a flush that would have reached them with it.*
Tasks that do not flush wait in a list of the connection and go to the loop together, as one task that runs them one after the other.

1. *Order.* Adding to the list and handing it over happen under one lock per connection. A task that may not wait takes along everything that was added before it. So the loop gets the tasks in the order in which they were
   added, which is the order in which Minecraft would have handed them over: if one of its threads adds `a` and somebody who knows about it adds `b`, then `a` is before `b`.
2. *Everybody else.* What else `Connection` does with its channel (new protocol, encryption, compression, closing, flushing in `tick`) hands the list over first. What the loop itself writes does not wait for tasks that are still
   in the queue, in Minecraft neither.
3. *Time.* Only tasks without a flush wait, and what they write would have waited for the next flush anyway. Every flush takes the list along. The list never holds more than 64 tasks, and packets that take long to write
   (chunks) do not wait at all, so the loop starts on them as early as ever. What is left to write after the tick are at most 63 small packets, some 50 µs, less than what the server thread saves by not waking the loop 63 times.
4. *Errors.* A task that throws does not keep the others from running, as in the loop itself. ∎

*What is assumed.* Other mods send through `Connection`. One that keeps the channel to itself and writes into it from the server thread, in the middle of a tick, might overtake packets of the same tick.

**Theorem 2 (`SharedCompression`).** *Compressing the same bytes twice gives the same bytes.* `CompressionEncoder` writes the length of a packet and what `Deflater` makes of it. All of them use a new `Deflater` with the same settings and reset it after
each packet, so the output is a function of the input alone. `SharedCompression` remembers inputs and outputs, and hands out an output only if the whole input is equal, byte by byte. Not even a hash has to be trusted: it only finds the candidate. ∎

- If somebody else is compressing the same bytes right now, the loop waits for them instead of doing the same work, for 5 ms at most. It would have been busy for that time itself.
- It is off as long as there is only one connection, and holds at most 1/128 of the memory the game may have, never more than 32 MB. The oldest go first. Each new large packet also takes out whatever is older than 30 s.
- If another mod changes `CompressionEncoder`, or puts another compressor into the pipeline, as Krypton does, Minecraft or that mod compresses.

**Theorem 3 (`TrackingRange`).** *Who sees which entity stays the same, only the range of an entity that is too far away anyway is not looked up.* Each time a player moves, `ChunkMap.move` asks every entity of the world whether this player
may see it, with 50 players and 1,000 entities up to 50,000 times per tick. `TrackedEntity.updatePlayer` compares the horizontal distance *d* with *min(r, v)*, where *r* is the range of the entity and *v* ≥ 32 the view distance of
the player in blocks. To find *r* it goes through a stream of everybody who rides on the entity.

1. If *d²* > *v²*, then *d* > *v* ≥ *min(r, v)* for every *r* ≥ 0, so the answer is "no" without knowing *r*. `TrackingRange` gives 0 in place of *r*: then the comparison is *d²* ≤ 0, and that is false as well, because *d²* > *v²* > 0. If the
   distance is not a number, *d²* > *v²* is false and Minecraft goes its own way. Everything else in the method runs as before, so a player who saw the entity a moment ago still hears that it is gone.
2. The stream of riders is empty exactly if nobody sits directly on the entity, because riders of riders need a rider. Then nobody needs to go through it. ∎

If another mod changes `updatePlayer`, it may see further than *v*, and the range is looked up each time.

**Theorem 4 (`LongArrays`).** *A packet gets the same bytes, and the same numbers come out of it.* Blocks and biomes of a chunk are arrays of `long`. Minecraft writes and reads them number by number, and checks for each one whether the
buffer still has room, whether somebody has freed it, and where in memory it goes.

1. `writeLong` puts eight bytes at the writer index, the highest one first (or the lowest, if the buffer says so with `order`), and moves the index by eight. So *n* of them put 8*n* bytes one after the other and move it by 8*n*. A
   `LongBuffer` of the same order over the same 8*n* bytes is defined to do exactly that. Reading is the same the other way round.
2. That the buffer has room is checked once for all: `ensureWritable` fails with the same exception as the first number that does not fit, and if there is less to read than there should be, Minecraft reads and finds the end itself.
3. Buffers in several pieces, those that may not be written to, and arrays with less than 16 numbers go Minecraft's way. ∎

**Theorem 5 (`SeenBy`).** *The set of players who see an entity gives the same answers as the one of Minecraft.* After each of the comparisons above, `updatePlayer` adds the player to that set or takes them out of it, and nearly always
they were in it, or not in it, already. In Minecraft that is a lookup in a hash table, at four places in memory that are rarely at hand. `SeenBy` keeps that set and one bit for each of the first 128 connections beside it.

1. *Seats.* A connection gets the number of its bit when somebody first asks for it, and keeps it. If all are taken, a new one gets the seat of a connection that is closed. The old one has none from then on, and `ConnectionSeats.changes` goes
   up by one. So as long as `changes` stays the same, two connections never have the same seat, and none gets another one.
2. *The bits.* If a set has seen the present `changes`, the bit of a seat is set exactly if the connection that sits there is in the set: `add`, `remove`, `clear` and the iterator change both together, and there is no other way in. If
   `changes` has moved, the bits are thrown away and written again from the set before anybody reads them.
3. *Answers.* With the bit set, `add` changes nothing and says so. With the bit not set, the same goes for `remove`. In all other cases, and for whoever has no seat, the set of Minecraft does what it always does. ∎

**What checks this.** `OutboxTest` runs random tasks from several threads and compares orders. `ConnectionTest` does the same with a real `Connection` and real event loops. `SharedCompressionTest` compares every byte with a new `Deflater`, from several threads
at once. `TrackingRangeTest` compares the answers for random distances, ranges and view distances, and for those exactly on the edge.
`SeenByTest` lets more players come and go than there are seats and asks both sets the same things. `LongArraysTest`
writes and reads arrays of all lengths in eleven kinds of buffers and compares them byte by byte with `writeLong`.

**What it brings.** Measured with 50 connections on one computer, without a game around them:

| | Minecraft | Damascium |
|---|---:|---:|
| server thread, 2,500 small packets in one tick, loops asleep | 4.7 ms | 0.28 ms |
| the same while the loops happen to be awake | 0.20 ms | 0.28 ms |
| loop, 60 kB that another player already got | 1.3 ms | 0.09 ms |
| loop, 60 kB that nobody else gets (median) | 1.591 ms | 1.604 ms |
| 24 arrays of 256 numbers, written | 83 to 138 µs | 3.5 to 4.4 µs |
| the same, read | 67 to 88 µs | 2.6 to 3.8 µs |
