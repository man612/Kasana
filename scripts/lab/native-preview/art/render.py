import bpy as b, math as m
from mathutils import Vector
from math import pi,sin,cos
b.ops.wm.read_factory_settings(use_empty=True)
s=b.context.scene;s.render.engine='CYCLES';s.cycles.samples=48;s.cycles.use_denoising=False
s.render.resolution_x=s.render.resolution_y=512;s.render.resolution_percentage=100;s.render.film_transparent=True
s.view_settings.view_transform='AgX';s.view_settings.look='AgX - Medium High Contrast'
s.world=b.data.worlds.new("Studio");s.world.color=(.28,.32,.42)
def mat(c,metal=0,rough=.3):
 a=b.data.materials.new(c);a.use_nodes=True;n=a.node_tree.nodes.get("Principled BSDF").inputs
 n['Base Color'].default_value=tuple((x/255)**2.2 for x in bytes.fromhex(c))+(1,);n['Metallic'].default_value=metal;n['Roughness'].default_value=rough
 return a
ink=mat('101527',.6);gold=mat('ffb550',.78,.21);silver=mat('c6dbec',.88,.22);shell=mat('515e77',.78,.28);blue=mat('284dcf',.08,.42);navy=mat('1c3984',.4);ice=mat('fff5dc');sky=mat('4d6381',.12);coral=mat('ff6336',.2);jade=mat('06ac8c',.64,.2);mint=mat('66ffe1',.24,.15)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
for p,w,r,c in [((-3,-4,5),570,4,(1,.92,.84)),((2,2,4),800,3,(.66,.83,1)),((4,-3,.2),220,2,(1,1,1)),((-4,1,0),240,1,(.48,.71,1))]:
 b.ops.object.light_add(type='AREA',location=p);l=b.context.object;l.data.energy=w;l.data.color=c;l.data.shape='DISK';l.data.size=r;aim(l,(0,0,0))
b.ops.object.camera_add();cam=s.camera=b.context.object;cam.data.type='ORTHO'
def done(name,p,scale,target=(0,0,0),tilt=0,spin=0):
 from mathutils import Matrix
 for o in list(s.objects):
  if o.type=="MESH":o.matrix_world=Matrix.Rotation(spin,4,"Z")@o.matrix_world
 cam.location=p;aim(cam,target);cam.rotation_euler.rotate_axis('Z',tilt);cam.data.ortho_scale=scale
 s.render.filepath='./'+name+'.png';b.ops.render.render(write_still=True)
 for o in list(s.objects):
  if o.type=='MESH':b.data.objects.remove(o,do_unlink=True)
def finish(a,r=0):
 o=b.context.object;o.data.materials.append(a)
 for f in o.data.polygons:f.use_smooth=True
 if r:
  v=o.modifiers.new('polish','BEVEL');v.width=r;v.segments=6;v.harden_normals=True
 o.modifiers.new('normals','WEIGHTED_NORMAL')
 return o
def box(p,d,a,r=.03):
 b.ops.mesh.primitive_cube_add(size=1,location=p);o=b.context.object;o.dimensions=d;b.ops.object.transform_apply(location=False,rotation=False,scale=True);return finish(a,r)
def cyl(p,r,h,a,front=True):
 b.ops.mesh.primitive_cylinder_add(vertices=80,radius=r,depth=h,location=p,rotation=(pi/2 if front else 0,0,0));return finish(a,min(.024,h*.2,r*.25))
def ring(p,r,t,a,rot=(pi/2,0,0)):
 b.ops.mesh.primitive_torus_add(major_radius=r,minor_radius=t,location=p,rotation=rot,major_segments=80);return finish(a)
box((0,0,0),(2.34,1.58,2.18),shell,.235)
for y,x,z,ma in [(-.76,2.12,1.96,silver),(-.8,2.04,1.88,ink),(-.86,1.91,1.75,shell),(-.88,1.75,1.6,ink)]:
 box((0,y,0),(x,.15,z),ma,.074)
for i in [-1,1]:
 for j in [-1,1]:cyl((i*.75,-.96,j*.68),.052,.045,silver)
 cyl((.98,-.88,i*.49),.083,.43,silver,False);cyl((.98,-.88,i*.49),.092,.08,gold,False)
for i in range(36):
 t=i*pi/18;box((.633*sin(t),-.96,.633*cos(t)),(.018,.03,.1 if i%3==0 else .044),gold if i%3==0 else silver,.006).rotation_euler.y=t
cyl((0,-1,0),.54,.1,shell);done('vault',(-3.5,-8,3.4),3.5,(0,-.14,0),-.055)
ring((0,-1.12,0),.49,.06,gold)
for i in range(3):box((0,-1.11,0),(.96,.1,.085),gold).rotation_euler.y=i*pi/3
cyl((0,-1.15,0),.22,.17,silver);cyl((0,-1.25,0),.158,.05,gold)
done('wheel',(0,-8,0),1.25)
for z in [-.22,.19]:box((0,0,z),(2,2.52,.12),blue,.058)
for i in range(8):box((.03,-.01,-.158+.043*i),(1.84,2.36,.043),ice,.018)
box((.46,-1.19,.065),(.28,.83,.04),coral,.014)
box((-.7,0,.246),(.08,2.46,.02),navy)
for i in range(7):
 y=-1+i/3;cyl((-.83,y,.26),.083,.028,ink,False);ring((-1,y,.065),.266,.042,gold,(pi/2,0,0))
box((.7,0,.26),(.145,2.5,.04),navy)
box((0,.18,.266),(1,1.52,.054),ice,.025)
for i in range(5):
 box((-.33,.66-i*.245,.297),(.1,.1,.022),coral if i==0 else blue)
 box((.115,.66-i*.245,.296),(.54 if i<4 else .33,.055,.02),navy if i==0 else sky)
for i in range(6):cyl((-.385+.156*i,-.57,.295),.04,.014,blue,False)
done('journal',(3,-5,8),3.52,(0,-.07,0),-.1,-.35)
# Precision instrument
for z,r,h,ma in [(0,1.21,.6,shell),(.23,1.23,.15,silver),(.31,1.17,.09,jade),(.36,1.09,.04,ink)]:cyl((0,0,z),r,h,ma,False)
ring((0,0,.38),1.13,.034,mint,(0,0,0))
for i in range(80):
 t=i*pi/40;box((1.21*sin(t),1.21*cos(t),-.048),(.042,.054,.348),silver,.01).rotation_euler.z=-t
for i in range(51):
 t=(i-25)*pi/33
 box((.91*sin(t),.91*cos(t),.41),(.04,.215 if i%5==0 else .11,.057),gold if i>40 else mint,.015).rotation_euler.z=-t
for i in range(3):box((-.155+i*.155,-.52+.048*i,.412),(.103,.13+.096*i,.066),mint)
done('gauge',(0,-5,9),2.72,(0,0,.09))
box((0,.38,.49),(.084,1.13,.09),gold,.04)
cyl((0,0,.5),.21,.155,silver,False);cyl((0,0,.59),.144,.08,gold,False)
done('needle',(0,0,9),2.04)
