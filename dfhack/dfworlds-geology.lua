-- Saves the rock layers and ores of a world for the dfworlds Minecraft mod.
--[====[
dfworlds-geology
================
Run this in Legends mode, right after exporting. It writes one file next to the
other exported files, with a name that ends in -geology.csv. It only reads the
world and changes nothing.

The file has a header with the format's version and the size of the world, then:

    layer: one layer of a profile, numbered from the surface down
    vein:  an ore, gem or other stone found inside a layer
    tile:  which profile lies under a world tile, and its climate
    end:   shows that the file is complete
]====]

if not dfhack.isWorldLoaded() then
    qerror('Load a world in Legends mode first.')
end

local world = df.global.world
local data = world.world_data
local inorganics = world.raws.inorganics.all

local function stone(index)
    if index < 0 or index >= #inorganics then return 'NONE' end
    return (inorganics[index].id:gsub('[,\r\n]', ' '))
end

-- The same name as the files of DFHack's own export, so that the mod can match them.
local filename = ('%s-%05d-%02d-%02d-geology.csv'):format(world.cur_savegame.save_dir,
    df.global.cur_year, dfhack.world.ReadCurrentMonth() + 1, dfhack.world.ReadCurrentDay())

local rows = {}
local function row(...)
    rows[#rows + 1] = table.concat({...}, ',')
end

local width, height = data.world_width, data.world_height
row('DFWORLDS_GEOLOGY', 1, width, height)

row('#layer', 'profile', 'number', 'type', 'stone', 'top', 'bottom')
row('#vein', 'profile', 'layer', 'stone', 'shape', 'nested_in', 'frequency')
for p = 0, #data.geo_biomes - 1 do
    local layers = data.geo_biomes[p].layers
    for l = 0, #layers - 1 do
        local layer = layers[l]
        row('layer', p, l, df.geo_layer_type[layer.type] or 'UNKNOWN', stone(layer.mat_index),
            layer.top_height, layer.bottom_height)
        for v = 0, #layer.vein_mat - 1 do
            row('vein', p, l, stone(layer.vein_mat[v]), df.inclusion_type[layer.vein_type[v]] or 'UNKNOWN',
                layer.vein_nested_in[v], layer.vein_freq[v])
        end
    end
end

row('#tile', 'x', 'y', 'profile', 'rainfall', 'drainage', 'temperature')
for y = 0, height - 1 do
    for x = 0, width - 1 do
        local tile = data.region_map[x]:_displace(y)
        row('tile', x, y, tile.geo_index, tile.rainfall, tile.drainage, tile.temperature)
    end
end
row('end')

local file = io.open(filename, 'w')
if not file then qerror('could not open file: ' .. filename) end
file:write(table.concat(rows, '\n'), '\n')
file:close()
print('Saved the rock layers to ' .. filename)
