# Jobs in town

Towns look for people, and you can be one of them. There are eight jobs, and each is about something else.

## Finding work

The [notice board](trading-halls.md#the-notice-board) in the hall lists the jobs that a town wants somebody for. Take one there, or talk to the person who hands out the work: the smith, an old farmer, the keeper of the tavern. The page of a town in the journal says what it looks for, too.

Small places offer three jobs and large ones six. It depends on the town: one that is short of food wants farmers and hunters, one at war wants guards and smiths, only one with a tavern wants an innkeeper, and one without neighbors has no use for a courier. Work that a town badly needs pays half as much again. Elves dig no mines and light no forges, and goblins hire nobody.

## Doing it

Ask for work, or read the board. You choose from two or three tasks, and new ones come every day. There are no shifts and nothing says how you do it, only an express letter has to arrive in time. The compass shows where to go in blue, and the journal keeps the task with your promises.

| Job | What only this job has |
| --- | --- |
| Miner | Find veins of different ores around the town. You keep what comes out. |
| Farmer | Find animals that belong to nobody, and lead them into town alive. |
| Hunter | Follow the trail of a beast that kills more than it eats, sign by sign, until you find it. |
| Smith | Make something for a certain person. The better you make it, the more they pay. |
| Town guard | Walk through the town and deal with what you find: a thief who runs, a quarrel to talk down, a lost purse to hand in or to keep. At night, hold off the monsters. |
| Bounty hunter | Find an outlaw in the wild. Beat them until they give up, tie their hands and lead them back: alive pays half as much again. |
| Courier | Carry letters across town or to other towns, between people who know each other. Good news and bad news are taken differently. |
| Innkeeper | Wait on the guests of the tavern. They only hint at what they want. Quick and right service brings tips, so does [a dish of your own](cooking.md) that they love, and regulars come back for their favorite. |

Most jobs also want goods now and then. It does not matter where you got them.

## Pay

An apprentice earns about this much:

| Work | Silver |
| --- | --- |
| Catching an outlaw | 12 to 14, half as much again alive |
| Tracking a beast | 9 |
| Holding off monsters | 6 |
| A round through the town, an evening in the tavern | 4 to 5 |
| Finding veins | 4 |
| Goods, animals and things you make | 3 to 7, more for costly things |
| Letters | 2 across town, up to 12 for the longest road |

A town pays about two thirds of what goods cost in a hall, and a little for the trouble. That is twice what a trader gives for them, but nobody gets rich by buying them.

## Rank

Every task is good work in that job, and a special order counts twice.

| Rank | Good work | What it brings |
| --- | --- | --- |
| Apprentice | 0 | Two tasks to choose from |
| Journeyman | 5 | A quarter more pay, three tasks, and new kinds of them |
| Expert | 15 | Half as much again, a special order every day, and traders in the towns you work for ask a tenth less |
| Master | 35 | Three quarters more, a third job, and once a masterwork as a gift |

Your rank belongs to you and not to the town. Take the same job elsewhere, and you go on where you were.

## Two jobs, and leaving one

You can have two jobs at once, in one town or in two, and a master of any job can have three. Leave one whenever you like, on the page "Work" in the journal or by telling your employer. They like you a little less for it, and much less if you leave in the middle of a task. Giving up only the task costs less than that.

## Trying it out

`/df job hunter 15` makes you an expert hunter. It needs cheats.

## In the code

| Where | What |
| --- | --- |
| `core`, package `job` | `Job`, `Rank`, `Pay`, `Openings` (what a town looks for), `Offers` (every task there is), `Menu` (what guests order), `Outlaw` |
| `core`, `coin/Prices` | What labor is paid |
| `job/Jobs` | Hiring, tasks, conversations and pay |
| `job/Work` | One way of working, with one class for each `Kind` of task |
| `job/JobData` | What is saved: who works where, their tasks and good work |
| `job/Bosses` | Who in a town hands out the work |

**A new task** for a job is one line in `Offers`, if it is one of the kinds there are.

**A new job** is a constant in `Job`, its tasks in `Offers`, when towns want it in `Openings`, and who hands it out in `Bosses`. The board, conversations, the journal, ranks and pay need nothing.

**A new way of working** is a constant in `Kind` and a class that implements `Work`, listed in `Work.ALL`. `Culling` is a short example.

Never rename a job or a kind: saves know them by name.
