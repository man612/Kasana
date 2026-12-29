package lajur.samples

/** In a 300 x 260 dp test fixture. Production components have no test hooks. */
data class TouchPath(val x:Int=150,val y:Int=130,val toX:Int=x,val toY:Int=y) {
    val drag get()=x!=toX || y!=toY
    fun back()=TouchPath(toX,toY,x,y)
}

fun primaryPath(id:Int)=when(id) {
    11 -> TouchPath(24,130,273,130)
    13 -> TouchPath(275)
    16,47 -> TouchPath(263)
    18 -> TouchPath(16,158,281,158)
    19 -> TouchPath(150,130,240,180)
    22,52 -> TouchPath(246)
    34 -> TouchPath(100,72,100,194)
    35 -> TouchPath(17,142,282,142)
    36 -> TouchPath()
    38 -> TouchPath(201)
    39 -> TouchPath(120,115)
    40 -> TouchPath(130,153)
    41 -> TouchPath(150,54,150,215)
    44 -> TouchPath(150,99,150,171)
    45,51 -> TouchPath(150,42)
    46 -> TouchPath(258,130,46,130)
    49 -> TouchPath(248)
    53 -> TouchPath(15,148,286,148)
    55 -> TouchPath(160,150)
    56 -> TouchPath(224,130,91,130)
    else -> TouchPath()
}

fun ExampleState.snapshot()=when(id) {
    13,39,55 -> "len="+text.length
    19 -> if(peak>.4f && !touching)"released" else "pending"
    34 -> order.joinToString("")
    50 -> "$n/"+text.length
    56 -> if(text.isNotEmpty())"deleted" else "$n"
    else -> "$n"
}

fun expected(id:Int)=when(id) {
    11,35,47 -> "4"
    13 -> "len=0"
    16,37 -> "2"
    18,53 -> "6"
    19 -> "released"
    34 -> "120"
    39 -> "len=7"
    41,44 -> "0"
    49 -> "5"
    50 -> "1/8"
    55 -> "len=6"
    else -> "1"
}

fun followUp(id:Int):Pair<TouchPath,String>?=when(id) {
    5,6,13,19,39,55 -> null
    11,18,35,41,44,46,53,56 -> primaryPath(id).back() to if(id==41 || id==44)"1" else "0"
    16,47 -> TouchPath(32) to "0"
    20 -> TouchPath(150,56) to "0"
    21 -> TouchPath(150,92) to "0"
    22 -> TouchPath() to "0"
    24 -> TouchPath(150,106) to "0"
    30,36,42,48 -> primaryPath(id) to "2"
    34 -> primaryPath(id).back() to "012"
    38 -> TouchPath(96) to "0"
    40 -> TouchPath(130,105) to "0"
    49 -> TouchPath(52) to "1"
    50 -> TouchPath() to "0/8"
    else -> primaryPath(id) to "0"
}
