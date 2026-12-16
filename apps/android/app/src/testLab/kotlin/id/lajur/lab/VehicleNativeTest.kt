package id.lajur.lab

import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class VehicleNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun save()=VehicleChange.Save("vehicle-test","Kendaraan uji","Honda","Scooter","",2024," ab   1234 cd ",12000,
        100_000_000,ledger.asOf.minusYears(1),VehicleMethod(VehicleType.Scooter,VehiclePreset.Default),true)
    private fun rejects(block:()->Unit){try{block();fail("Expected refusal")}catch(_:IllegalArgumentException){}}
    @Test fun sourceCurvesAndLeapAnniversary(){
        val start=LocalDate.of(2020,2,29)
        val anchor=VehicleAnchor(start,100_000_000,VehicleMethod(VehicleType.Sedan,VehiclePreset.Default))
        assertEquals(100_000_000L,vehicleValue(anchor,start))
        assertEquals(80_000_000L,vehicleValue(anchor,LocalDate.of(2021,2,28)))
        assertEquals(68_000_000L,vehicleValue(anchor,LocalDate.of(2022,2,28)))
        assertEquals(73_983_562L,vehicleValue(anchor,LocalDate.of(2021,8,30)))
        assertEquals(82_000_000L,vehicleValue(anchor.copy(method=VehicleMethod(VehicleType.Suv,VehiclePreset.Default)),start.plusYears(1)))
        assertEquals(86_000_000L,vehicleValue(anchor.copy(method=anchor.method.copy(preset=VehiclePreset.Slow)),start.plusYears(1)))
        assertEquals(74_000_000L,vehicleValue(anchor.copy(method=anchor.method.copy(preset=VehiclePreset.Fast)),start.plusYears(1)))
        assertEquals(49_000_000L,vehicleValue(anchor.copy(method=anchor.method.copy(preset=VehiclePreset.Custom,rate=30.0)),start.plusYears(2)))
        assertEquals(40_000_000L,vehicleValue(anchor.copy(method=anchor.method.copy(preset=VehiclePreset.Straight,rate=30.0)),start.plusYears(2)))
        assertEquals(10_000_000L,vehicleValue(anchor.copy(method=anchor.method.copy(preset=VehiclePreset.Straight,rate=30.0)),start.plusYears(100)))
        assertEquals(100_000_000L,vehicleValue(anchor.copy(method=VehicleMethod(VehicleType.Bicycle,VehiclePreset.Manual)),start.plusYears(100)))
        assertFalse(VehicleMethod(VehicleType.Bicycle,VehiclePreset.Default).valid)
        assertTrue(VehicleMethod(VehicleType.Bicycle,VehiclePreset.Straight,20.0).valid)
        assertFalse(VehicleMethod(VehicleType.Ufo,VehiclePreset.Straight,20.0).valid)
        assertFalse(VehicleMethod(VehicleType.Rocket,VehiclePreset.Straight,20.0).valid)
        assertFalse(VehicleMethod(VehicleType.Sedan,VehiclePreset.Custom).valid)
    }
    @Test fun assetSnapshotNeverCreatesCashFlowOrRewritesEarlierPeriods(){
        assertTrue(ledger.catalog.vehicles.isEmpty())
        val l=ledger.changeVehicle(save())
        val a=l.vehicleAccount("vehicle-test")
        assertEquals(80_000_000L,l.vehicleBalance(a.id))
        assertEquals("AB 1234 CD",l.vehicle(a.id)!!.plate)
        assertEquals(ledger.months.first().closing+80_000_000,l.months.first().closing)
        assertEquals(ledger.months[1].closing,l.months[1].closing)
        assertEquals(ledger.entries,l.entries)
        assertTrue(a !in l.manualAccounts()&&a !in l.goalEligibleAccounts())
        assertFalse(l.accepts(l.begin(a).copy(digits="100000")))
        assertFalse(l.accepts(l.begin().copy(kind=Kind.Transfer,to=a,digits="100000")))
        rejects{l.changeVehicle(save())}
        rejects{l.changeVehicle(save().copy(id="invalid",mileage=10_000_001))}
        rejects{l.changeVehicle(save().copy(id="invalid",year=1899))}
        rejects{l.changeVehicle(save().copy(id="invalid",purchaseDate=ledger.asOf.plusDays(1)))}
    }
    @Test fun methodRevisionAndOverrideAreAtomicNoncashAndProtected(){
        val l=ledger.changeVehicle(save())
        val sample=ledger.asOf.minusMonths(6)
        val before=l.vehicle("vehicle-test")!!.estimate(sample)
        val edit=l.changeVehicle(save().copy(create=false,name="Motor uji",method=VehicleMethod(VehicleType.Scooter,VehiclePreset.Custom,25.0)))
        val p=edit.vehicle("vehicle-test")!!
        assertEquals(before,p.estimate(sample))
        assertEquals(80_000_000L,p.anchor.value)
        assertEquals(60_000_000L,p.estimate(ledger.asOf.plusYears(1)))
        assertEquals(l.months.first().closing,edit.months.first().closing)
        rejects{edit.changeVehicle(save().copy(create=false,price=12))}
        val adjusted=edit.changeVehicle(VehicleChange.Override(p.id,70_000_000,"valuation-1"))
        assertEquals(70_000_000L,adjusted.vehicleBalance(p.id))
        assertEquals(52_500_000L,adjusted.vehicle(p.id)!!.estimate(ledger.asOf.plusYears(1)))
        val row=adjusted.entries.single{it.id=="valuation-1"}
        assertTrue(row.balanceAdjustment&&!row.isCashFlow)
        assertEquals(-10_000_000L,row.signed)
        assertEquals(l.months.first().expense,adjusted.months.first().expense)
        assertEquals(l.months.first().income,adjusted.months.first().income)
        assertEquals(l.months[1].closing,adjusted.months[1].closing)
        rejects{adjusted.trash(row.id)}
        rejects{adjusted.changeVehicle(VehicleChange.Override(p.id,0,"valuation-1"))}
        val zero=adjusted.changeVehicle(VehicleChange.Override(p.id,0,"valuation-2"))
        assertEquals(0L,zero.vehicleBalance(p.id))
        val deleted=zero.changeVehicle(VehicleChange.Delete(p.id))
        assertTrue(deleted.catalog.vehicles.isEmpty())
        assertEquals(ledger.balances,deleted.balances)
        assertEquals(ledger.entries,deleted.entries)
    }
}
