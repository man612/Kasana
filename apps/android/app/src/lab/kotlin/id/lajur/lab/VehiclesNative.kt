@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal enum class VehicleClass(val rates:List<Int>){
    Sedan(listOf(20,15,12,10,8,7,6,5,5,4)),Suv(listOf(18,14,11,10,8,7,6,5,5,4)),
    Truck(listOf(15,12,10,9,8,7,6,5,5,4)),Luxury(listOf(25,18,14,12,10,8,7,6,5,5)),Ev(listOf(22,17,13,10,8,7,6,5,5,4)),Motorcycle(listOf(20,15,12,10,8,7,6,5,5,4))
}
internal enum class VehicleType(val key:String,val title:String,val family:String,val curve:VehicleClass?=null){
    Motorcycle("motorcycle","Motor","motorcycles",VehicleClass.Motorcycle),Scooter("scooter","Skuter","motorcycles",VehicleClass.Motorcycle),
    Automatic("automatic","Motor matik","motorcycles",VehicleClass.Motorcycle),SportBike("sportBike","Motor sport","motorcycles",VehicleClass.Motorcycle),
    Underbone("underbone","Motor bebek","motorcycles",VehicleClass.Motorcycle),Trail("trail","Motor trail","motorcycles",VehicleClass.Motorcycle),
    Cruiser("cruiser","Motor cruiser","motorcycles",VehicleClass.Motorcycle),Touring("touring","Motor touring","motorcycles",VehicleClass.Motorcycle),
    ElectricBike("electricBike","Motor listrik","motorcycles",VehicleClass.Ev),
    Sedan("sedan","Sedan","cars",VehicleClass.Sedan),Hatchback("hatchback","Hatchback","cars",VehicleClass.Sedan),
    Hybrid("hybrid","Mobil hibrida","cars",VehicleClass.Sedan),Suv("suv","SUV","cars",VehicleClass.Suv),
    Mpv("mpv","MPV","cars",VehicleClass.Suv),Pickup("pickup","Pikap","cars",VehicleClass.Truck),
    Van("van","Van","cars",VehicleClass.Truck),Truck("truck","Truk","commercial",VehicleClass.Truck),
    Ev("ev","Mobil listrik","cars",VehicleClass.Ev),SportCar("sportCar","Mobil sport","cars",VehicleClass.Luxury),
    ClassicCar("classicCar","Mobil klasik","cars"),Bus("bus","Bus","commercial"),Minibus("minibus","Minibus","commercial"),
    Taxi("taxi","Taksi","commercial"),Angkot("angkot","Angkot","commercial"),Emergency("emergency","Kendaraan darurat","commercial"),
    HeavyEquipment("heavyEquipment","Alat berat","commercial"),
    Bicycle("bicycle","Sepeda","mobility"),Ebike("ebike","Sepeda listrik","mobility"),Wheelchair("wheelchair","Kursi roda","mobility"),
    Powerchair("powerchair","Kursi roda listrik","mobility"),MobilityScooter("mobilityScooter","Skuter mobilitas","mobility"),
    KickScooter("kickScooter","Skuter dorong","mobility"),Ship("ship","Kapal","watercraft"),Boat("boat","Perahu","watercraft"),Yacht("yacht","Yacht","watercraft"),
    Helicopter("helicopter","Helikopter","aircraft"),Plane("plane","Pesawat","aircraft"),Jet("jet","Jet","aircraft"),
    Ufo("ufo","UFO","fictional"),Rocket("rocket","Roket","fictional"),Trex("trex","T-Rex","fictional"),
    Velociraptor("velociraptor","Velociraptor","fictional"),Triceratops("triceratops","Triceratops","fictional"),Other("other","Lainnya","other");
    fun presets()=if(curve!=null)VehiclePreset.entries else if(family=="fictional")listOf(VehiclePreset.Manual)else listOf(VehiclePreset.Straight,VehiclePreset.Manual)
    fun defaultPreset()=if(curve==null)VehiclePreset.Manual else VehiclePreset.Default
}
internal enum class VehiclePreset(val key:String,val title:String,val hasRate:Boolean=false){
    Default("class-default","Kurva standar"),Slow("slow","Lambat"),Average("average","Rata-rata"),Fast("fast","Cepat"),
    Custom("custom","Persentase tetap",true),Straight("straight-line","Garis lurus",true),Manual("manual","Nilai manual")
}
@kotlinx.serialization.Serializable
internal data class VehicleMethod(val type:VehicleType,val preset:VehiclePreset,val rate:Double?=null,val floor:Double=10.0){
    val valid get()=preset in type.presets()&&floor.isFinite()&&floor in 0.0..100.0&&
        (!preset.hasRate||rate!=null)&&(rate==null||rate.isFinite()&&rate in 0.0..100.0)
}
@kotlinx.serialization.Serializable
internal data class VehicleAnchor(val date:LocalDate,val value:Long,val method:VehicleMethod,val override:Boolean=false)
@kotlinx.serialization.Serializable
internal data class VehicleProfile(val id:String,val make:String,val model:String,val trim:String,val year:Int,val plate:String,
    val mileage:Int?,val purchasePrice:Long,val purchaseDate:LocalDate,val anchors:List<VehicleAnchor>){
    val anchor get()=anchors.last()
    val method get()=anchor.method
    fun estimate(date:LocalDate)=vehicleValue(anchors.lastOrNull{it.date<=date}?:anchors.first(),date)
}
internal fun vehicleValue(anchor:VehicleAnchor,asOf:LocalDate):Long{
    val m=anchor.method
    require(m.valid&&anchor.value>=0)
    if(asOf<=anchor.date||m.preset==VehiclePreset.Manual)return anchor.value
    val original=BigDecimal.valueOf(anchor.value)
    val floor=original.multiply(BigDecimal.valueOf(m.floor).movePointLeft(2))
    var value=original
    var cursor=anchor.date
    var year=0
    fun yearly():Double=when(m.preset){
        VehiclePreset.Custom,VehiclePreset.Straight->requireNotNull(m.rate)/100.0
        else->((m.type.curve?.rates?.getOrNull(year)?:4)*when(m.preset){VehiclePreset.Slow->.7;VehiclePreset.Fast->1.3;else->1.0}/100.0).coerceAtMost(1.0)
    }
    while(cursor<asOf&&value>floor){
        val next=cursor.plusYears(1)
        val elapsed=ChronoUnit.DAYS.between(cursor,minOf(next,asOf)).toDouble()/ChronoUnit.DAYS.between(cursor,next)
        val rate=yearly()
        value=if(m.preset==VehiclePreset.Straight)original.multiply(BigDecimal.valueOf((1-rate*(year+elapsed)).coerceAtLeast(0.0)))
            else value.multiply(BigDecimal.valueOf(1-rate*elapsed))
        value=value.max(floor)
        cursor=next
        year++
    }
    return value.setScale(0,RoundingMode.HALF_UP).longValueExact()
}
internal enum class VehicleIssue{Invalid,Missing,History,Replay}
internal class VehicleFailure(val issue:VehicleIssue):IllegalArgumentException(issue.name)
internal sealed interface VehicleChange{
    val id:String
    data class Save(override val id:String,val name:String,val make:String,val model:String,val trim:String,val year:Int,val plate:String,
        val mileage:Int?,val price:Long,val purchaseDate:LocalDate,val method:VehicleMethod,val create:Boolean):VehicleChange
    data class Override(override val id:String,val value:Long,val key:String):VehicleChange
    data class Delete(override val id:String):VehicleChange
}
internal fun Ledger.vehicle(id:String?)=catalog.vehicles.firstOrNull{it.id==id}
internal fun Ledger.vehicleAccount(id:String)=accounts.single{it.id==id}
internal fun Ledger.vehicleBalance(id:String)=balances.getValue(vehicleAccount(id))
private fun vehicleRequire(ok:Boolean,issue:VehicleIssue=VehicleIssue.Invalid){if(!ok)throw VehicleFailure(issue)}
private val vehicleAdjustmentCategory=Category("lab-vehicle-adjustment","Penilaian kendaraan","#888888","arrow-swap-vehicle-valuation",null,"internal")
internal fun Ledger.canDeleteVehicle(id:String):Boolean{
    val rows=entries.filter{it.account.id==id}
    val ids=rows.map{it.id}.toSet()
    return rows.all{it.balanceAdjustment&&it.category.id==vehicleAdjustmentCategory.id}&&
        (planned+deleted.flatMap{it.entries}).none{it.account.id==id}&&
        catalog.groups.none{g->g.transactionIds.any{it in ids}}&&
        catalog.goals.none{g->g.shares.any{it.accountId==id}}&&bills.none{it.accountId==id}
}
internal fun Ledger.changeVehicle(change:VehicleChange):Ledger{
    val current=vehicle(change.id)
    fun profile()=current?:throw VehicleFailure(VehicleIssue.Missing)
    return when(change){
        is VehicleChange.Save->{
            vehicleRequire((current==null)==change.create,VehicleIssue.Missing)
            val plate=change.plate.trim().replace(Regex("\\s+")," ").uppercase(java.util.Locale.ROOT)
            vehicleRequire(change.id.isNotBlank()&&change.name.trim().length in 1..200&&change.make.trim().length in 1..100&&
                change.model.trim().length in 1..100&&change.trim.length<=100&&change.year in 1900..(asOf.year+1)&&plate.length<=32&&
                (change.mileage==null||change.mileage in 0..10_000_000)&&change.price in 1..ACCOUNT_INPUT_LIMIT&&
                change.purchaseDate<=asOf&&change.purchaseDate.year>=1900&&change.method.valid)
            if(current==null){
                vehicleRequire(accounts.none{it.id==change.id})
                val anchor=VehicleAnchor(change.purchaseDate,change.price,change.method)
                val p=VehicleProfile(change.id,change.make.trim(),change.model.trim(),change.trim.trim(),change.year,plate,change.mileage,
                    change.price,change.purchaseDate,listOf(anchor))
                val account=Account(change.id,change.name.trim(),"#5584c7",change.name.trim().take(2).uppercase(),p.estimate(asOf),asOf)
                copy(accounts=accounts+account,catalog=catalog.copy(accounts=catalog.accounts+(account.id to AccountInfo("vehicle",0)),vehicles=catalog.vehicles+p))
            }else{
                vehicleRequire(change.price==current.purchasePrice&&change.purchaseDate==current.purchaseDate)
                val nextAnchors=if(current.method==change.method)current.anchors else current.anchors+VehicleAnchor(asOf,vehicleBalance(current.id),change.method)
                val p=current.copy(make=change.make.trim(),model=change.model.trim(),trim=change.trim.trim(),year=change.year,plate=plate,
                    mileage=change.mileage,anchors=nextAnchors)
                val a=vehicleAccount(p.id).copy(name=change.name.trim(),initials=change.name.trim().take(2).uppercase())
                fun remap(row:Entry)=if(row.account.id==a.id)row.copy(account=a)else row
                copy(accounts=accounts.map{if(it.id==a.id)a else it},entries=entries.map(::remap),planned=planned.map(::remap),
                    deleted=deleted.map{it.copy(entries=it.entries.map(::remap))},catalog=catalog.copy(vehicles=catalog.vehicles.map{if(it.id==p.id)p else it}))
            }
        }
        is VehicleChange.Override->{
            val p=profile()
            vehicleRequire(change.value in 0..ACCOUNT_INPUT_LIMIT)
            vehicleRequire(change.key.isNotBlank()&&change.key !in appliedDrafts&&(entries+planned+deleted.flatMap{it.entries}).none{it.id==change.key},VehicleIssue.Replay)
            val old=vehicleBalance(p.id)
            if(old==change.value)return this
            val row=Entry(change.key,asOf,vehicleAccount(p.id),vehicleAdjustmentCategory,"Penilaian kendaraan",checkedSum(change.value,-old),"bankTransfer",null,time=asOfTime,balanceAdjustment=true)
            val revised=p.copy(anchors=p.anchors+VehicleAnchor(asOf,change.value,p.method,true))
            copy(categories=if(vehicleAdjustmentCategory in categories)categories else categories+vehicleAdjustmentCategory,
                entries=(listOf(row)+entries).sortedByDescending{it.date},catalog=catalog.copy(vehicles=catalog.vehicles.map{if(it.id==p.id)revised else it}),
                appliedDrafts=appliedDrafts+change.key)
        }
        is VehicleChange.Delete->{
            profile();vehicleRequire(canDeleteVehicle(change.id),VehicleIssue.History)
            val removed=entries.filter{it.account.id==change.id}.map{it.id}.toSet()
            copy(accounts=accounts.filterNot{it.id==change.id},entries=entries.filterNot{it.id in removed},catalog=catalog.copy(
                accounts=catalog.accounts-change.id,records=catalog.records-removed,vehicles=catalog.vehicles.filterNot{it.id==change.id},
                accountGroups=catalog.accountGroups.map{it.copy(accountIds=it.accountIds-change.id)}))
        }
    }
}
