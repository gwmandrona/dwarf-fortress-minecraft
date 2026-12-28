# Armies

When two peoples are at war, their armies take the road. You can meet one on its way, learn whose war it is, fight for it or against it, and what you do decides how history goes on.

## A march

1. **It gathers** in the town it comes from. If you know that town or the one it is after, word of it reaches you.
2. **It marches** along roads and bridges, a little slower than you walk, and rests once on the way. Its camp has a fire, tents and a banner.
3. **It may meet an enemy.** In about four of ten marches, the defenders send an army too. It waits on the road, closer to its own town, and the two fight there.
4. **It lies before the town** for three to five minutes, and then attacks. If you are there, that is a [raid](living-world.md#raids) that you can fight in. If nobody is, chance decides, and the numbers of both sides count.

The army sets out from the nearest settlement of its people, and one of their named soldiers leads it. That person is missing at home until it is over. A few soldiers stand for the whole army: 6 for the smallest, 12 for the largest. Some of them carry a banner in the color of their people, the same as on their tents, so you can tell two armies apart.

To find one, ask people **Have you heard any rumors?** An army comes before all other rumors. They mark it on your map: red if it would attack you, purple if not. The mark moves along with it.

## Talking to the captain

Use the captain, who walks in front. Goblin armies attack strangers, so there is nobody to talk to, unless you are one of their own.

- **What is this war about?** You hear who began it, when and why.
- **How strong are you?** You hear how many they are, how many they were, and what they know about the enemy.
- **Let me fight for you.** They warn you that their enemy will hold it against you: 10 standing. If you agree, the promise is in your journal.

## Fighting for an army

- Stay within 160 blocks. While you are with it, its soldiers forgive a stray blow, and its enemies attack you too. Their guards count as soldiers then, so fighting those is no crime. Townspeople are still townspeople.
- You are paid after each battle that your side wins: 10 silver, 2 more for each enemy you beat, and 10 for scouting, up to 60. Your standing with them rises too.
- If your side loses, or their peoples make peace, you are free of your promise.
- You can leave whenever you like, without pay. If you kill one of your own, they turn on you.

## Turning the tide

- **Scout.** Ask the captain what more you can do. Get within 56 blocks of the enemy's army or, if there is none, go to the town they are after. Then tell the captain what you saw. The army fights better from then on, and finds only half as many soldiers in the town.
- **Warn the town.** If you know that an army is coming, you can tell anyone there who has a name. The attack will find them ready: they fight better, and twice as many soldiers defend the town. It earns you 5 standing.
- **Stop it yourself.** Each soldier you beat takes a share of the army along. When two thirds have fallen, the rest runs, and the town never sees them. Its people thank you.

## What follows from it

- Every march, battle and attack becomes history. People tell of it as news, and it is in the story of the town. If you fought, your name is in it.
- An army that has lost soldiers on the way attacks with fewer, so what you do on the road counts even if you are not there for the end.
- Generals can die, and then their people have lost someone. Towns lose people in battles too.
- A town that you are in, or that you care about, is never taken by chance. See [what is safe](living-world.md#what-is-safe-from-it). No army marches on [your own fortress](fortress.md) this way. It has its own sieges.

## Settings

- **Raids and armies** on the [World settings](settings.md) page turns them off together with raids. History still has its wars then, but out of your sight.
- `/gamerule dfworlds:armies false` turns off only the armies on the roads.
- `/df army` sends one past the place where you stand, and `/df battle` has two armies fight there. Both need cheats, and can start a war between two peoples nearby.
- On Peaceful, there are none.

## Limits

- It needs an export that says who holds each town. See [The living world](living-world.md#limits).
- Armies march only where there is a way over land. Wars across the sea are decided out of sight.
- You meet armies that set out or attack within 24 map tiles of you. The others are part of history only.
- When something blocks them for 15 seconds, they are moved a few steps on.
- Tents stand only on level, open ground. The camp is gone some time after everyone has left, unless you changed it.
- While you are out of the game, time stands still for them.
- Every number here is a first guess, and has not been tried in long play.

## How it works

- `Chronicler.wars` decides who marches, in `core/.../living`. A `Campaign` is an army on its way. It starts with an "army marched" event and ends with an attack, a lost battle, peace, or by turning back. Seasons finish those that no player has to do with.
- `Armies` keeps the armies around the players going, once a second. Where nobody is near, an army is only a number of blocks travelled. It tells history how each one fares, and asks it to decide the battles that nobody sees. `ArmyData` saves them.
- Within 88 blocks of a player, `Host` gives an army bodies. They go beyond 136 blocks, and are made anew each time. `Camps` puts up the tents and takes them away.
- An attack on a town with a player in it becomes a `Raid` with the id of its campaign, and `Raids` plays it out. Raids that a season brings get an army for the last stretch of their way as well.
- `Soldiers.pledge` says who fights beside whom. `ArmyTalk` is what the captain says. `Ranks` in `core/.../army` holds the numbers.
- `CampaignTest` lets campaigns play out in history, `ArmyGameTest` marches with armies in a real server, and `ArmyClientTest` does so in a real client and takes pictures.
