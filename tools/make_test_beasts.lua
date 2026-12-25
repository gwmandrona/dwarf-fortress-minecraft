-- Runs dfhack/dfworlds-beasts.lua against a made-up stand-in for the game, to make the file the tests read.
-- Usage, from the repository's root: lua5.4 tools/make_test_beasts.lua core/src/test/resources/beasts/

-- A vector as DFHack shows it: numbered from 0, with an error for anything outside it.
local function vector(items)
    return setmetatable({}, {
        __len = function() return #items end,
        __index = function(_, i)
            assert(math.type(i) == 'integer' and i >= 0 and i < #items, 'no item ' .. tostring(i))
            return items[i + 1]
        end,
    })
end

-- A structure, with an error for a field it does not have.
local function struct(fields)
    return setmetatable(fields, {__index = function(_, name) error('no field ' .. tostring(name)) end})
end

local function creature(id, description)
    return struct{creature_id = id, caste = vector{struct{description = description}}}
end

dfhack = struct{
    isWorldLoaded = function() return true end,
    df2utf = function(text) return text end,
    world = struct{ReadCurrentMonth = function() return 0 end, ReadCurrentDay = function() return 1 end},
}
df = struct{global = struct{cur_year = 200, world = struct{
    cur_savegame = struct{save_dir = 'region1'},
    raws = struct{creatures = struct{all = vector{
        creature('DWARF', 'A short, sturdy creature fond of drink and industry.'),
        creature('FORGOTTEN_BEAST_9', 'A great one-eyed tick.  It has two long, spiral horns and it moves deliberately.  Its rose taupe exoskeleton is leathery.  Beware its fire!'),
        creature('TITAN_1', 'A huge blob composed of salt.  It undulates rhythmically.  Beware its deadly dust!'),
        struct{creature_id = 'DEMON_1', caste = vector{}},
    }}},
}}}

local folder = arg[1]
local open = io.open
io.open = function(name, mode) return open(folder .. name, mode) end
dofile('dfhack/dfworlds-beasts.lua')
