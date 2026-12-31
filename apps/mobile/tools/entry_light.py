"""LAJUR • Bake one fixed softbox for the transaction sheet.
blender -b -t 3 -P apps/mobile/tools/entry_light.py
"""
from pathlib import Path
import bpy
from mathutils import Vector

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = 'CYCLES'
scene.cycles.samples = 28
scene.cycles.use_denoising = False
scene.render.resolution_x, scene.render.resolution_y = 400, 240
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.view_settings.view_transform = 'Standard'
scene.world = bpy.data.worlds.new("Darkroom")
scene.world.color = (0, 0, 0)
bpy.ops.object.camera_add(location=(0, 0, 12))
scene.camera = bpy.context.object
scene.camera.data.type = 'ORTHO'
scene.camera.data.ortho_scale = 10

bpy.ops.mesh.primitive_plane_add(size=11)
surface = bpy.context.object
coat = bpy.data.materials.new('Graphite')
coat.use_nodes = True
bsdf = coat.node_tree.nodes.get("Principled BSDF")
bsdf.inputs['Base Color'].default_value = (.14, .15, .19, 1)
bsdf.inputs['Roughness'].default_value = .47
surface.data.materials.append(coat)

for x, y, z, width, depth, power in [(-.9, 3.5, 2.5, 5, 2, 56), (.1, 3.18, .35, 6.5, .15, 4)]:
    bpy.ops.object.light_add(type='AREA', location=(x, y, z))
    lamp = bpy.context.object
    lamp.rotation_euler = (Vector((0, 2, 0)) - lamp.location).to_track_quat('-Z', 'Y').to_euler()
    lamp.data.shape = 'RECTANGLE'
    lamp.data.size, lamp.data.size_y, lamp.data.energy = width, depth, power

# Feather the bottom of the light pass into the live material.
tree = coat.node_tree
mix = tree.nodes.new("ShaderNodeMixShader")
clear = tree.nodes.new("ShaderNodeBsdfTransparent")
xyz = tree.nodes.new("ShaderNodeSeparateXYZ")
coords = tree.nodes.new("ShaderNodeTexCoord")
fade = tree.nodes.new("ShaderNodeMapRange")
fade.inputs[1].default_value, fade.inputs[2].default_value = .02, .51
fade.interpolation_type = 'SMOOTHSTEP'
tree.links.new(coords.outputs['Window'], xyz.inputs[0])
tree.links.new(xyz.outputs['Y'], fade.inputs[0])
tree.links.new(fade.outputs[0], mix.inputs[0])
tree.links.new(clear.outputs[0], mix.inputs[1])
tree.links.new(bsdf.outputs[0], mix.inputs[2])
tree.links.new(mix.outputs[0], tree.nodes.get("Material Output").inputs[0])
scene.render.filepath = str(Path(__file__).resolve().parents[1] / 'assets/entry-light.png')
bpy.ops.render.render(write_still=True)
