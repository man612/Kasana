"""LAJUR character study. Run Blender 4.3 from the package root.
The rig is orthographic. Lights, mesh, eye direction and poses are authored here.
"""
import bpy as b
import math as m
from mathutils import Vector
from pathlib import Path
import os

out=Path(os.environ.get('PIPIT_OUT','build/sprites')).resolve()
out.mkdir(parents=True,exist_ok=True)
b.ops.wm.read_factory_settings(use_empty=True)
scene=b.context.scene
scene.render.engine='CYCLES'
scene.cycles.samples=int(os.environ.get('PIPIT_SAMPLES','48'))
scene.cycles.use_denoising=False
scene.cycles.max_bounces=4
scene.render.resolution_x=252
scene.render.resolution_y=224
scene.render.resolution_percentage=100
scene.render.film_transparent=True
scene.render.image_settings.file_format='WEBP'
scene.render.image_settings.color_mode='RGBA'
scene.render.image_settings.quality=94
scene.view_settings.view_transform='AgX'
scene.view_settings.look='AgX - Medium High Contrast'
scene.world=b.data.worlds.new('Daylight')
scene.world.color=(.37,.41,.57)
def material(name,rgb,rough=.46,velvet=False):
    mat=b.data.materials.new(name)
    mat.use_nodes=True
    tree=mat.node_tree
    bs=tree.nodes['Principled BSDF']
    bs.inputs['Base Color'].default_value=(*rgb,1)
    bs.inputs['Roughness'].default_value=rough
    if velvet:
        bs.inputs['Sheen Weight'].default_value=.16
        bs.inputs['Sheen Roughness'].default_value=.48
        noise=tree.nodes.new('ShaderNodeTexNoise')
        noise.inputs['Scale'].default_value=172
        bump=tree.nodes.new('ShaderNodeBump')
        bump.inputs['Strength'].default_value=.20
        bump.inputs['Distance'].default_value=.003
        tree.links.new(noise.outputs['Fac'],bump.inputs['Height'])
        tree.links.new(bump.outputs[0],bs.inputs['Normal'])
    return mat
navy=material('Midnight velvet',(.008,.014,.047),.56,True)
milk=material('Vanilla',(.98,.89,.75),.62,True)
coral=material('Strawberry',(.98,.16,.145),.62,True)
beak=material('Apricot',(1.0,.24,.008),.42)
honey=material('Mango',(1,.45,.008),.39)
rim=material('Espresso',(.022,.009,.018),.45)
pupil=material('Glass',(.007,.004,.013),.19)
white=material('Pearl',(1,1,1))
white.node_tree.nodes['Principled BSDF'].inputs['Emission Color'].default_value=(1,1,1,1)
white.node_tree.nodes['Principled BSDF'].inputs['Emission Strength'].default_value=1.6
def mesh(name,mat,points,faces):
    me=b.data.meshes.new(name)
    me.from_pydata(points,[],faces)
    me.update()
    ob=b.data.objects.new(name,me)
    scene.collection.objects.link(ob)
    me.materials.append(mat)
    for poly in me.polygons: poly.use_smooth=True
    return ob
def ball(name,mat,xyz,r,angle=0):
    b.ops.mesh.primitive_uv_sphere_add(segments=64,ring_count=40,location=xyz)
    ob=b.context.object
    ob.name=name
    ob.scale=r
    ob.rotation_euler.z=angle
    ob.data.materials.append(mat)
    for poly in ob.data.polygons: poly.use_smooth=True
    return ob
def tube(name,mat,coords,radius):
    cu=b.data.curves.new(name,'CURVE')
    cu.dimensions='3D'
    cu.bevel_depth=radius
    cu.bevel_resolution=6
    cu.resolution_u=24
    line=cu.splines.new('BEZIER')
    line.bezier_points.add(len(coords)-1)
    for p,co in zip(line.bezier_points,coords):
        p.co=co[:3]
        p.handle_right_type=p.handle_left_type='AUTO'
        p.radius=co[3]
    ob=b.data.objects.new(name,cu)
    scene.collection.objects.link(ob)
    cu.materials.append(mat)
    return ob
def faceZ(x,y):
    return .909*m.sqrt(max(0,1-(x/1.20)**2-((y+.04)/1.03)**2))
def make_face():
    n=144
    pts=[(0,-.25,faceZ(0,-.25))]
    faces=[]
    for k in range(1,45):
        for i in range(n):
            t=i*m.tau/n
            r=k/44
            x=.985*m.cos(t)*r
            y=-.225+.776*m.sin(t)*r
            if m.sin(t)>0:y-=.208*m.exp(-(x/.205)**2)*r
            pts.append((x,y,faceZ(x,y)+.008))
            a=(k-1)*n+i+1
            nxt=(k-1)*n+(i+1)%n+1
            faces.append((0,a,nxt) if k==1 else (a-n,nxt-n,nxt,a))
    ob=mesh('Heart mask',milk,pts,faces)
    shell=ob.modifiers.new('Soft lip','SOLIDIFY')
    shell.thickness=.019
    bevel=ob.modifiers.new('Rounded','BEVEL')
    bevel.width=.009
    bevel.segments=3
def light(x,y,z,p,w,h):
    b.ops.object.light_add(type='AREA',location=(x,y,z))
    ob=b.context.object;ob.data.shape='RECTANGLE'
    ob.data.size=w;ob.data.size_y=h;ob.data.energy=p
    ob.rotation_euler=Vector((x,y,z)).to_track_quat('Z','Y').to_euler()
light(-3.2,4,4.6,480,3.5,3.2)
light(3,2,-1.7,560,2.4,2.3)
light(3,-2,3,125,3,2)
b.ops.object.camera_add(location=(0,0,8))
scene.camera=b.context.object;scene.camera.data.type='ORTHO';scene.camera.data.ortho_scale=3.49
root=b.data.objects.new("Pivot",None);scene.collection.objects.link(root)
ball('Plush',navy,(0,-.04,0),(1.20,1.03,.909))
make_face()
for x,y,z,a in [(-.08,.99,-.16,-.73),(.075,.974,-.13,-1.13)]:
    ball('Tuft',navy,(x,y,z),(.087,.248,.119),a)
for side in [-1,1]:
    x=.708*side;y=-.383
    pad=ball('Blush',coral,(x,y,faceZ(x,y)+.014),(.170,.094,.052))
    pad.rotation_euler.y=side*.54
    pad.rotation_euler.x=.32
    pad.rotation_euler.z=side*.08
# Five rounded petals on a tiny star-shaped clip
for j in range(5):
    a=m.tau*j/5+.18
    ball('Petal',honey,(.82+.121*m.sin(a),.642+.121*m.cos(a),.518),(.085,.13,.085),-a)
ball('Centre',beak,(.82,.642,.585),(.102,.102,.064))
for ob in list(scene.objects):
    if ob.type=='MESH':ob.parent=root
# Poses are rendered from the same mesh. Do not swap to a painted sprite.
for mode in os.environ.get('PIPIT_POSES','rest,left,right,look,blink,sleep,smile,wave,high').split(','):
    dynamic=[]
    def detail(ob):
        ob.parent=root
        dynamic.append(ob)
        return ob
    joy=mode in ('smile','wave','high')
    sleep=mode=='sleep'
    dx={'left':-1,'right':1}.get(mode,0)
    dy=1 if mode=='look' else 0
    root.rotation_euler=(.075*dy+.10*sleep,.085*dx,.038*dx-.046*joy)
    for side in [-1,1]:
        x=.45*side
        y=-.084
        z=faceZ(x,y)+.026
        if joy or sleep or mode=='blink':
            d=(.086 if joy else -.063)
            points=[]
            for u in [-1,-.72,0,.72,1]:
                xx=x+.17*u
                yy=y+d*(1-2*u*u)
                points.append((xx,yy,faceZ(xx,yy)+.023,.22 if abs(u)==1 else 1))
            detail(tube('Eyelid',rim,points,.041))
        else:
            x+=dx*.056
            y-=dy*.051
            z=faceZ(x,y)+.013
            eye=detail(ball('Eye',pupil,(x,y,z),(.196,.221,.118)))
            eye.rotation_euler.y=side*.26
            detail(ball('Catchlight',white,(x-.048,y+.078,z+.101),(.046,.046,.022)))
            detail(ball('Spark',white,(x+.049,y-.054,z+.111),(.016,.016,.01)))
        wave=side==-1 and mode in ('wave','high')
        if wave:
            high=mode=='high'
            dynamic.append(ball('Flipper',navy,(-1.15 if high else -1.26,-.31 if high else -.50,.29),(.218,.489,.21),.32 if high else .92))
        else:
            dynamic.append(ball('Flipper',navy,(.91*side,-.79,.39),(.249,.414,.242),-side*.92))
    if joy:
        detail(ball('Smile',rim,(0,-.353,.945),(.141,.138,.099)))
        detail(ball('Tongue',coral,(0,-.405,1.035),(.086,.055,.026)))
    detail(ball('Lower',beak,(0,-.337-.135*joy,.942),(.138,.077,.111)))
    detail(ball('Beak',honey,(0,-.254,.98),(.195,.105,.138)))
    scene.render.filepath=str(out/(mode+'.webp'))
    b.ops.render.render(write_still=True)
    for ob in dynamic:b.data.objects.remove(ob,do_unlink=True)
