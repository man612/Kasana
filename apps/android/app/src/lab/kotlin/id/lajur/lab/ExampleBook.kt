package id.lajur.lab

import java.time.YearMonth

// Built only for the temporary demo. Never enrich imported, connected, empty or saved books.
internal fun Ledger.exampleSession():Session {
    val today=asOf
    val accounts=activeManual()
    val tag=catalog.tags.first()
    val period=YearMonth.from(today)
    val capital=Portfolio("demo-equity","Saham Indonesia",description="Harga simulasi, bukan harga bursa.",events=buildList{
        for(i in 11 downTo 0){
            val date=period.minusMonths(i.toLong()).atDay(2)
            add(PortfolioEvent("top-$i",PortfolioEventKind.Deposit,date,if(i==11)15_000_000 else 1_250_000))
            if(i==11){
                add(PortfolioEvent("buy-b",PortfolioEventKind.Buy,date,symbol="BBCA",units=800,price=8600,fee=12000))
                add(PortfolioEvent("buy-t",PortfolioEventKind.Buy,date,symbol="TLKM",units=1400,price=3150,fee=7500))
            }
            if(i==5)add(PortfolioEvent("buy-a",PortfolioEventKind.Buy,date,symbol="ASII",units=1300,price=4850,fee=9000))
            if(i==3)add(PortfolioEvent("div",PortfolioEventKind.Dividend,date,375000,note="Dividen tunai"))
            if(i==1)add(PortfolioEvent("sale",PortfolioEventKind.Sell,date,symbol="BBCA",units=100,price=9400,fee=2500))
            val mark=date.plusDays(6)
            add(PortfolioEvent("b-$i",PortfolioEventKind.Price,mark,symbol="BBCA",price=9550L-i*75+(i%3)*65))
            add(PortfolioEvent("t-$i",PortfolioEventKind.Price,mark,symbol="TLKM",price=2970L+i*17-(i%2)*60))
            if(i<=5)add(PortfolioEvent("a-$i",PortfolioEventKind.Price,mark,symbol="ASII",price=5280L-i*80))
        }
        add(PortfolioEvent("fee",PortfolioEventKind.Fee,today.minusDays(3),15000,note="Administrasi"))
    })
    val fund=Portfolio("demo-fund","Dana pensiun",PortfolioKind.Retirement,"Reksa dana contoh",events=buildList{
        for(i in 5 downTo 0){
            val date=period.minusMonths(i.toLong()).atDay(4)
            add(PortfolioEvent("fund-$i",PortfolioEventKind.Deposit,date,1_500_000))
            add(PortfolioEvent("unit-$i",PortfolioEventKind.Buy,date,symbol="DANA-ID",units=1000,price=1210L-i*10))
            add(PortfolioEvent("value-$i",PortfolioEventKind.Price,date.plusDays(3),symbol="DANA-ID",price=1230L-i*10))
        }
    })
    val platform=VenturePlatform("demo-coop","Mitra Nusantara",description="Pendanaan usaha lokal")
    val date=today.minusMonths(10)
    val venture=VentureDeal("demo-coffee","Kedai Kopi Senja",date,platform.id,VentureSubtype.SingleCompany,
        company="Kopi Senja",principal=12_000_000,expectedExit=today.plusYears(2),events=listOf(
            VentureEvent("initial",VentureEventKind.Initial,date),
            VentureEvent("capital",VentureEventKind.CapitalCall,date.plusMonths(2),1_500_000),
            VentureEvent("valuation",VentureEventKind.NavUpdate,date.plusMonths(4),nav=14_200_000),
            VentureEvent("yield",VentureEventKind.Distribution,today.minusDays(9),650000),
            VentureEvent("latest",VentureEventKind.NavUpdate,today.minusDays(4),nav=14_750_000)))
    val book=savePortfolio(capital).savePortfolio(fund)
        .saveVenturePlatform(platform).saveVentureDeal(venture)
        .changeVehicle(VehicleChange.Save("demo-bike","Motor harian","Honda","Vario","125",today.year-2,
            "CONTOH 01",12850,24_000_000,today.minusMonths(21),VehicleMethod(VehicleType.Scooter,VehiclePreset.Default),true))
        .changeVehicle(VehicleChange.Override("demo-bike",17_250_000,"demo-appraisal"))
        .changeVehicle(VehicleChange.Save("demo-mpv","Mobil keluarga","Hyundai","Stargazer","",today.year-3,
            "CONTOH 02",41602,275_000_000,today.minusMonths(36),VehicleMethod(VehicleType.Mpv,VehiclePreset.Default),true))
        .changeVehicle(VehicleChange.Override("demo-mpv",198_000_000,"demo-appraisal-mpv"))
        .changeVehicle(VehicleChange.Save("demo-fazzio","Motor kampus","Yamaha","Fazzio","",today.year-1,
            "CONTOH 03",3820,23_000_000,today.minusMonths(14),VehicleMethod(VehicleType.Scooter,VehiclePreset.Default),true))
        .changeVehicle(VehicleChange.Override("demo-fazzio",18_750_000,"demo-appraisal-fazzio"))
        .changeVehicle(VehicleChange.Save("demo-urbano","Sepeda lipat","Polygon","Urbano","5",today.year-4,
            "",null,5_200_000,today.minusMonths(24),VehicleMethod(VehicleType.Bicycle,VehiclePreset.Manual),true))
        .changeVehicle(VehicleChange.Override("demo-urbano",3_950_000,"demo-appraisal-urbano"))
        .changeLoan(LoanChange.Save("demo-loan","Renovasi rumah",LoanKind.Personal,24_000_000,19_000_000,
            8.0,24,today.minusMonths(6),1_000_000,1_200_000,25,"Koperasi contoh","0001",true))
        .changeLoan(LoanChange.Pay("demo-loan",accounts.maxBy{balances.getValue(it)}.id,1_000_000,"demo-payment"))
        .changeLoan(LoanChange.Note("demo-loan","Angsuran setiap tanggal 25"))
        .changeAccountGroup(AccountGroupChange.Create("demo-group","Belanja harian",null,"BH","#557FC5"))
        .changeAccountGroup(AccountGroupChange.Link("demo-group",accounts.takeLast(3).map{it.id}.toSet()))
        .saveRule(AutoRule("demo-coffee-rule","Tandai pembelian kopi",enabled=false,
            conditions=listOf(AutoCondition(text="kopi")),actions=listOf(AutoAction(AutoActionKind.Tags,setOf(tag.id)))))
    val category=entries.first{it.isCashFlow && it.signed<0 && !it.category.protected}.category
    val templates=listOf("Makan siang" to "35000","Ongkos pulang" to "18000").mapIndexed{i,(name,value)->
        val purpose=if(i==0)"Makan & minum" else "Transportasi"
        val selected=entries.firstOrNull{it.category.name==purpose}?.category?:category
        TransactionTemplate("demo-$i",name,Kind.Expense,accounts.last().id,value,selected.id,null,emptySet(),"cash",name)
    }
    val old=book.catalog.budget?.let{b->
        val last=period.minusMonths(1)
        b.copy(id="demo-previous",name="Anggaran bulan lalu",start=last.atDay(1),end=last.atEndOfMonth(),
            lines=b.lines.map{it.copy(id="last-"+it.id)})
    }
    val removed=Entry("demo-discard",today.minusDays(4),accounts.last(),category,"Contoh struk ganda",-15000,"cash",null)
    val csv=parseCsv("date,amount,note\n${today.minusDays(3)},-25000,Kopi pagi contoh\n${today.minusDays(2)},-35000,Makan siang contoh")
    val meal=categories.firstOrNull{it.name=="Makan & minum"}?:category
    val mapping=defaultCsvMap(csv,book,GeneralPrefs(accounts.last().id)).copy(categoryId=meal.id)
    val imported=book.importCsv(csv,mapping,setOf(1,2),"demo-meals").first
    // Replace aggregate counts only for verified, consecutive sample transactions.
    // These links never post, generate, or change the underlying journal entries.
    val schedules=imported.bills.map{bill->
        val next=bill.due?:return@map bill
        val note=when(bill.name){
            "Internet rumah"->bill.name
            "Musik premium"->"Langganan musik"
            "Streaming film"->"Langganan streaming"
            "Paket internet"->"Paket internet seluler"
            else->return@map bill
        }
        val periods=mutableListOf<BillPeriod>()
        for(i in 1..minOf(12,bill.historicalPaid,bill.historicalLinks)){
            val date=next.minusMonths(i.toLong())
            val row=imported.entries.singleOrNull{it.note==note && it.date==date &&
                it.account.id==bill.accountId && it.signed<0 && -it.signed==bill.expectedAmount}?:break
            periods.add(BillPeriod(date,BillPeriodStatus.Paid,row.id))
        }
        if(periods.isEmpty() || bill.periods.isNotEmpty())bill else bill.copy(
            start=minOf(bill.start,periods.last().due),periods=periods.reversed(),
            historicalPaid=bill.historicalPaid-periods.size,historicalLinks=bill.historicalLinks-periods.size)
    }
    val trackers=imported.catalog.trackers.map{tracker->
        val categoriesForLine=imported.trackerRows(tracker).map{it.category}.filterNot{it.protected}.distinctBy{it.id}
        if(tracker.lines.isNotEmpty() || categoriesForLine.isEmpty())tracker else tracker.copy(
            lines=categoriesForLine.take(4).mapIndexed{i,c->TrackerLine("demo-line-"+tracker.id+"-"+i,c.name,null,setOf(c.id))})
    }
    return Session(ledger=imported.copy(bills=schedules,catalog=imported.catalog.copy(trackers=trackers,budgetHistory=listOfNotNull(old)),
        deleted=listOf(DeletedBatch(listOf(removed),false))),templates=templates,
        journalViews=listOf(JournalView("Uang masuk",JournalFilter(kind=Kind.Income)),
            JournalView("Uang keluar",JournalFilter(kind=Kind.Expense))),
        pivotBookmarks=listOf(PivotBookmark("Arus kas per kategori",period.atDay(1).toString(),today.toString(),null,PivotAxis.Category.name)),
        tagAlerts=listOf(TagAlert(tag.id,TagCadence.Monthly,1,500000)))
}
