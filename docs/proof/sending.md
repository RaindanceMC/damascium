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

**Theorem 2 (`Once`).** *Compressing the same bytes twice gives the same bytes.* `CompressionEncoder` writes the length of a packet and what `Deflater` makes of it. All of them use a new `Deflater` with the same settings and reset it after
each packet, so the output is a function of the input alone. `Once` remembers inputs and outputs, and hands out an output only if the whole input is equal, byte by byte. Not even a hash has to be trusted: it only finds the candidate. ∎

- If somebody else is compressing the same bytes right now, the loop waits for them instead of doing the same work, for 5 ms at most. It would have been busy for that time itself.
- It is off as long as there is only one connection, and holds at most 1/128 of the memory the game may have, never more than 32 MB. The oldest go first. Each new large packet also takes out whatever is older than 30 s.
- If another mod changes `CompressionEncoder`, or puts another compressor into the pipeline, as Krypton does, Minecraft or that mod compresses.

**What checks this.** `OutboxTest` runs random tasks from several threads and compares orders. `ConnectionTest` does the same with a real `Connection` and real event loops. `OnceTest` compares every byte with a new `Deflater`, from several threads
at once.

**What it brings.** Measured with 50 connections on one computer, without a game around them:

| | Minecraft | Damascium |
|---|---:|---:|
| server thread, 2,500 small packets in one tick, loops asleep | 4.7 ms | 0.28 ms |
| the same while the loops happen to be awake | 0.20 ms | 0.28 ms |
| loop, 60 kB that another player already got | 1.3 ms | 0.09 ms |
| loop, 60 kB that nobody else gets (median) | 1.591 ms | 1.604 ms |
