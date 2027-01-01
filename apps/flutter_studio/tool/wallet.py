"""blender -b -t 4 -P tool/wallet.py   (run in package root, Blender 4.3)."""
import bpy
from math import sin,cos,pi
from mathutils import Vector
import os
bpy.ops.wm.read_factory_settings(use_empty=True)
scene=bpy.context.scene
scene.render.engine='CYCLES'
scene.cycles.samples=36
scene.cycles.max_bounces=4
scene.cycles.use_denoising=False
scene.render.resolution_x=scene.render.resolution_y=512
scene.render.resolution_percentage=100
scene.render.film_transparent=True
scene.render.image_settings.color_mode='RGBA'
scene.view_settings.view_transform='Khronos PBR Neutral'
scene.world=bpy.data.worlds.new("Studio")
scene.world.color=(.24,.24,.28)
def material(name,color,rough=.45,metal=0,grain=False):
    m=bpy.data.materials.new(name); m.use_nodes=True
    tree=m.node_tree
    bs=tree.nodes.get("Principled BSDF")
    bs.inputs["Base Color"].default_value=(*color,1)
    bs.inputs["Metallic"].default_value=metal
    bs.inputs["Roughness"].default_value=rough
    if grain:
        v=tree.nodes.new('ShaderNodeTexVoronoi')
        v.feature='DISTANCE_TO_EDGE'; v.inputs["Scale"].default_value=86
        tex=tree.nodes.new("ShaderNodeTexCoord")
        tree.links.new(tex.outputs["Object"],v.inputs["Vector"])
        bump=tree.nodes.new('ShaderNodeBump')
        bump.inputs['Strength'].default_value=.53
        bump.inputs['Distance'].default_value=.0028
        tree.links.new(v.outputs[0],bump.inputs["Height"])
        tree.links.new(bump.outputs[0],bs.inputs['Normal'])
    return m
blue=material('Cobalt',(.022,.082,.69),.43,0,True)
edge=material('Edge paint',(.005,.014,.14),.4)
thread=material('Thread',(.245,.5,1),.5)
slate=material('Lining',(.006,.011,.04),.62,0,True)
silver=material('Palladium',(.89,.93,.98),.21,.91)
dark=material('Steel',(.04,.05,.1),.28,.72)
def extrude(name,points,z,t,bev,mat):
    n=len(points)
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata([(x,y,h) for h in (z-t,z) for x,y in points],[],
         [list(reversed(range(n))),list(range(n,2*n))]+[(j,(j+1)%n,n+(j+1)%n,n+j) for j in range(n)])
    mesh.update()
    obj=bpy.data.objects.new(name,mesh); scene.collection.objects.link(obj)
    obj.data.materials.append(mat)
    mod=obj.modifiers.new("Rounded lip",'BEVEL');mod.width=bev;mod.segments=5
    obj.modifiers.new('Normals','WEIGHTED_NORMAL')
    return obj
def outline(l,b,r,t,a,slope=0):
    ps=[]
    for j,(x,y) in enumerate([(r-a,t-a),(l+a,t-a),(l+a,b+a),(r-a,b+a)]):
        for i in range(13):
            u=(j+i/12)*pi/2
            ps.append((x+a*cos(u),y+a*sin(u)))
        if j==0:
            ps.extend([(r-a-(r-l-2*a)*k/64,t) for k in range(1,64)])
    return [(x,y-slope*(.5+.5*sin(2.4*max(-.65,min(x,.65))))*min(1,(y-b)/.6)) for x,y in ps]
def seam(points,z):
    import bisect
    p=[Vector((x,y,z)) for x,y in points+[points[0]]]
    distances=[0.]
    for a,b in zip(p,p[1:]): distances.append(distances[-1]+(a-b).length)
    def at(x):
        i=bisect.bisect(distances,x)-1
        return p[i].lerp(p[i+1],(x-distances[i])/(distances[i+1]-distances[i]))
    for name,depth,m,h in [('Groove',.014,edge,-.007),('Flax',.008,thread,.002)]:
        c=bpy.data.curves.new(name,'CURVE')
        c.dimensions='3D'; c.bevel_depth=depth; c.bevel_resolution=2; c.use_fill_caps=True
        c.materials.append(m)
        count=round(distances[-1]/.098)
        for j in range(count):
            spl=c.splines.new('POLY')
            spl.points.add(2)
            for k,pt in enumerate(spl.points):
                co=at((j+.36*k)*distances[-1]/count)
                pt.co=(*co.xy,z+h+(.006 if k==1 else 0),1)
        scene.collection.objects.link(bpy.data.objects.new(name,c))
def shoot(name):
    scene.render.filepath=os.path.abspath("assets/wallet_"+name+".png")
    bpy.ops.render.render(write_still=True)
def light(x,y,z,p,w,h):
    bpy.ops.object.light_add(type='AREA',location=(x,y,z))
    obj=bpy.context.object; obj.data.energy=p; obj.data.shape='RECTANGLE'
    obj.data.size=w;obj.data.size_y=h
    obj.rotation_euler=Vector((x,y,z)).to_track_quat('Z','Y').to_euler()
light(-3,4,4,445,4,1.6)
light(3,1.6,2,190,.6,4.5)
light(-2,-3,1,80,4,.65)
bpy.ops.object.camera_add(location=(0,.48,9))
scene.camera=bpy.context.object; scene.camera.data.type='ORTHO'; scene.camera.data.ortho_scale=3.68
extrude('Back',outline(-1.63,-1.15,1.63,1.06,.31),-.17,.19,.075,blue)
extrude('Gusset',outline(-1.6,-1.13,1.6,.99,.29),-.08,.12,.045,edge)
extrude('Suede',outline(-1.55,-1.1,1.55,.93,.27),0,.09,.035,slate)
shoot("back")
for ob in list(scene.objects):
    if ob.type=='MESH': ob.hide_render=True
extrude('Welt',outline(-1.63,-1.16,1.63,.60,.30,.33),.09,.1,.042,edge)
extrude('Face',outline(-1.63,-1.11,1.63,.58,.298,.33),.255,.18,.076,blue)
seam(outline(-1.5,-.98,1.5,.45,.185,.33),.254)
for x in [-1.17,-.96]:
    extrude('Lajur',[(x,-.65),(x+.14,-.65),(x+.27,-.27),(x+.13,-.27)],.301,.055,.017,silver)
extrude('Clasp base',outline(.785,-.695,1.737,.085,.32),.32,.08,.035,edge)
extrude('Clasp',outline(.79,-.652,1.737,.095,.315),.402,.1,.042,blue)
seam(outline(.877,-.565,1.645,.01,.229),.401)
for r,h,m in [(.214,.437,dark),(.195,.47,silver),(.145,.477,dark),(.137,.493,silver)]:
    extrude('Snap',[(1.19+r*cos(j*pi/36),-.28+r*sin(j*pi/36)) for j in range(72)],h,.03,.012,m)
shoot("face")
