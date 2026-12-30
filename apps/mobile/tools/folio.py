"""Original LAJUR wallet. Blender 4.3, run with blender -b -t 3 -P apps/mobile/tools/folio.py.
Orthographic surfaces only. All labels and balances stay live in Expo.
"""
from pathlib import Path
import bpy
from mathutils import Vector
import math

out = Path(__file__).resolve().parents[1] / "assets/folio"
out.mkdir(exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene=bpy.context.scene
scene.render.engine='CYCLES'
scene.cycles.samples=28
scene.cycles.use_denoising=False
scene.cycles.max_bounces=4
scene.render.film_transparent=True
scene.render.image_settings.file_format='PNG'
scene.render.image_settings.color_mode='RGBA'
scene.render.resolution_percentage=100
scene.view_settings.view_transform='AgX'
scene.view_settings.look='AgX - Medium High Contrast'
world=bpy.data.worlds.new("Studio")
world.use_nodes=True
world.node_tree.nodes['Background'].inputs[0].default_value=(0.25,0.245,0.23,1)
scene.world=world
bpy.ops.object.camera_add(location=(0,0,12))
scene.camera=bpy.context.object
scene.camera.data.type='ORTHO'
scene.camera.data.ortho_scale=10

def strip(loc, width, height, power, color):
    bpy.ops.object.light_add(type='AREA',location=loc)
    light=bpy.context.object
    light.rotation_euler=(-Vector(loc)).to_track_quat('-Z','Y').to_euler()
    light.data.shape='RECTANGLE'
    light.data.size=width
    light.data.size_y=height
    light.data.color=color
    light.data.energy=power

strip((-5,5,4),7,1.2,410,(1,.98,.94))
strip((4,4,1.5),5,.8,440,(1,.94,.90))
strip((6,-2,2),2,5,225,(1,.86,.74))
strip((-3,-5,2),6,.55,155,(.97,.94,.91))
strip((1,3.8,7),4,.36,125,(1,1,1))

def finish(name,color,metal,rough,grain=0):
    m=bpy.data.materials.new(name)
    m.use_nodes=True
    n=m.node_tree.nodes
    bs=n.get("Principled BSDF")
    bs.inputs['Base Color'].default_value=(*color,1)
    bs.inputs['Metallic'].default_value=metal
    bs.inputs['Roughness'].default_value=rough
    if grain:
        noise=n.new("ShaderNodeTexNoise")
        noise.inputs['Scale'].default_value=138
        noise.inputs['Detail'].default_value=1.5
        bump=n.new("ShaderNodeBump")
        bump.inputs['Strength'].default_value=grain
        bump.inputs['Distance'].default_value=.016
        m.node_tree.links.new(noise.outputs['Fac'],bump.inputs['Height'])
        m.node_tree.links.new(bump.outputs['Normal'],bs.inputs['Normal'])
    return m

paper=finish('Uncoated cotton',(.78,.74,.66),.04,.68,.22)
ink=finish('Inset ink',(.009,.008,.008),.12,.44)
tangerine=finish('Vermilion',(.99,.101,.004),.13,.32)
leather=finish('Pebble leather',(.006,.006,.006),.09,.58,.66)
edge=finish('Burnished edge',(.048,.045,.044),.18,.34)
thread=finish('Waxed thread',(.093,.089,.085),.01,.65,.32)
parts=[]
def plate(name,points,z,depth,bevel,material):
    mesh=bpy.data.meshes.new(name)
    count=len(points)
    vertices=[(x,y,h) for h in (z-depth,z) for x,y in points]
    faces=[tuple(range(count)),tuple(reversed(range(count,2*count)))]
    for i in range(count):
        j=(i+1)%count
        faces.append((i,i+count,j+count,j))
    mesh.from_pydata(vertices,[],faces)
    mesh.update()
    obj=bpy.data.objects.new(name,mesh)
    scene.collection.objects.link(obj)
    obj.data.materials.append(material)
    mod=obj.modifiers.new("Machined chamfer","BEVEL")
    mod.width=bevel
    mod.segments=6
    mod.use_clamp_overlap=False
    mod.harden_normals=True
    parts.append(obj)

def render(name,width,height):
    scene.render.resolution_x=width
    scene.render.resolution_y=height
    scene.render.filepath=str(out/(name+'.png'))
    bpy.ops.render.render(write_still=True)
    for obj in parts:
        bpy.data.objects.remove(obj,do_unlink=True)
    parts.clear()

plate('Cotton',[(-5.1,3.3),(5.1,3.3),(5.1,-3.3),(-5.1,-3.3)],0,.1,.02,paper)
# Offset ink on cotton. A terraced relief crosses the edge of the sun.
disc=[(3.18+.86*math.cos(i*math.pi/60),1.67-.86*math.sin(i*math.pi/60)) for i in range(120)]
plate('Sun',disc,.024,.026,.013,tangerine)
for i in range(28):
    line=[]
    for j in range(90):
        t=j/89
        y=-1.52+3.12*t+.22*math.sin(t*7.8)+.091*math.sin(17*t+i*.115)-.123*i
        line.append((.4+4.92*t,y))
    plate('Contour',line+[(x,y-.044) for x,y in reversed(line)],.044,.022,.006,ink)
render("cotton",864,544)

# The mouth follows the lip of the native touch surface. The centre is left clear.
def profile(point):
    t=max(0,min(1,(point+1.15)/2.53))
    return 1.67+.62*t*t*(3-2*t)
for z,shift,mat in [(0,0,edge),(.09,.058,leather)]:
    points=[(-5.2,1.67-shift)]+[(i*.1,profile(i*.1)-shift) for i in range(-14,18)]+[(5.2,2.29-shift),(5.2,-2.5),(-5.2,-2.5)]
    plate("Shell",points,z,.135,.055,mat)
# Saddle stitching follows the curved fold.
for i in range(62):
    x=-4.91+i*.16
    y=profile(x)-.21
    h=profile(x+.103)-.20
    plate('Stitch',[(x,y),(x+.103,h),(x+.103,h-.027),(x,y-.027)],.106,.024,.011,thread)
render("leather",1000,460)
