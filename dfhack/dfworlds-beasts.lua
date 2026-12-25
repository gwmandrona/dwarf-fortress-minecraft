-- Saves what the unique beasts of a world look like, for the dfworlds Minecraft mod.
--[====[
dfworlds-beasts
===============
Run this in Legends mode, right after exporting. It writes one file next to the
other exported files, with a name that ends in -beasts.tsv. It only reads the
world and changes nothing.

The file has a header with the format's version, then one line for each kind of
forgotten beast, titan and demon, with tabs between the parts:

    beast: the id of the creature, and the game's description of it
    end:   shows that the file is complete
]====]

if not dfhack.isWorldLoaded() then
    qerror('Load a world in Legends mode first.')
end

local world = df.global.world
local creatures = world.raws.creatures.all

-- The same name as the files of DFHack's own export, so that the mod can match them.
local filename = ('%s-%05d-%02d-%02d-beasts.tsv'):format(world.cur_savegame.save_dir,
    df.global.cur_year, dfhack.world.ReadCurrentMonth() + 1, dfhack.world.ReadCurrentDay())

local function is_unique(id)
    return id:find('^FORGOTTEN_BEAST') or id:find('^TITAN') or id:find('^DEMON')
end

local rows = {'DFWORLDS_BEASTS\t1'}
local count = 0
for i = 0, #creatures - 1 do
    local creature = creatures[i]
    if is_unique(creature.creature_id) and #creature.caste > 0 then
        local words = dfhack.df2utf(creature.caste[0].description):gsub('%s+', ' ')
        rows[#rows + 1] = table.concat({'beast', creature.creature_id, words}, '\t')
        count = count + 1
    end
end
rows[#rows + 1] = 'end'

local file = io.open(filename, 'w')
if not file then qerror('could not open file: ' .. filename) end
file:write(table.concat(rows, '\n'), '\n')
file:close()
print(('Saved what %d beasts look like to %s'):format(count, filename))
