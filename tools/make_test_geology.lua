-- Runs dfhack/dfworlds-geology.lua against a made-up stand-in for the game, to make the file the tests read.
-- Usage, from the repository's root: lua5.3 tools/make_test_geology.lua core/src/test/resources/geology/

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

-- The size and name of the built-in sample world, so that the two go together.
local WIDTH, HEIGHT = 33, 33
local TYPES = {[0] = 'SOIL', 'SEDIMENTARY', 'METAMORPHIC', 'IGNEOUS_EXTRUSIVE', 'IGNEOUS_INTRUSIVE'}
local SHAPES = {[0] = 'TOTAL', 'VEIN', 'CLUSTER', 'CLUSTER_SMALL', 'CLUSTER_ONE'}

local ids, inorganics = {}, {}
local function stone(id)
    if not ids[id] then
        ids[id] = #inorganics
        inorganics[#inorganics + 1] = struct{id = id}
    end
    return ids[id]
end

local function layer(type, id, top, bottom, veins)
    local mats, nested, shapes, frequencies = {}, {}, {}, {}
    for i, vein in ipairs(veins or {}) do
        mats[i], shapes[i], nested[i], frequencies[i] = stone(vein[1]), vein[2], vein[3] or -1, vein[4] or 50
    end
    return struct{type = type, mat_index = stone(id), top_height = top, bottom_height = bottom, vein_mat = vector(mats),
        vein_nested_in = vector(nested), vein_type = vector(shapes), vein_freq = vector(frequencies)}
end

local function profile(...)
    return struct{layers = vector{...}}
end

local profiles = vector{
    profile(
        layer(0, 'LOAM', 0, -3),
        layer(1, 'LIMESTONE', -4, -23, {{'HEMATITE', 1}, {'LIGNITE', 2}, {'LAPIS LAZULI', 3}}),
        layer(2, 'MARBLE', -24, -43, {{'CINNABAR', 1}}),
        layer(4, 'GABBRO', -44, -63, {{'KIMBERLITE', 1}, {'DIAMOND_CLEAR', 3, 0}, {'MICROCLINE', 2}})),
    profile(
        layer(3, 'BASALT', 0, -29, {{'NATIVE_COPPER', 1}}),
        layer(4, 'GRANITE', -30, -59, {{'CASSITERITE', 1}, {'NATIVE_GOLD', 1}})),
    profile(),
}

local columns = {}
for x = 1, WIDTH do
    columns[x] = {_displace = function(_, y)
        assert(y >= 0 and y < HEIGHT)
        -- The west has the first profile and the east the second. One tile has the empty one.
        return struct{geo_index = (x == 17 and y == 8) and 2 or x <= 16 and 0 or 1, rainfall = 50, drainage = 40, temperature = 65}
    end}
end

local folder = assert(arg[1], 'give the folder to write to')
df = struct{
    geo_layer_type = TYPES,
    inclusion_type = SHAPES,
    global = struct{
        cur_year = 125,
        world = struct{
            cur_savegame = struct{save_dir = folder .. 'sample'},
            raws = struct{inorganics = struct{all = vector(inorganics)}},
            world_data = struct{world_width = WIDTH, world_height = HEIGHT, geo_biomes = profiles, region_map = vector(columns)},
        },
    },
}
dfhack = struct{
    isWorldLoaded = function() return true end,
    world = struct{ReadCurrentMonth = function() return 0 end, ReadCurrentDay = function() return 1 end},
}
qerror = error
dofile('dfhack/dfworlds-geology.lua')
