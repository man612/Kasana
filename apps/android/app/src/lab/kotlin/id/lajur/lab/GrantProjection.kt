package id.lajur.lab

import android.util.JsonReader
import android.util.JsonToken

// Narrow, synthetic two-account projection of GET /accounts. No credential,
// dynamic URL or networking. A malformed or missing field is never a grant.
// Parse tokens rather than coercing strings, rounding balances or accepting
// the last occurrence of a repeated owner flag.
internal fun decodeGrantProjection(payload:String?):List<GrantAccount>? {
    if(payload==null || payload.length !in 1..4096)return null
    return runCatching {
        JsonReader(payload.reader()).use { input->
            fun string():String {
                require(input.peek()==JsonToken.STRING)
                return input.nextString()
            }
            fun number():Long {
                require(input.peek()==JsonToken.NUMBER)
                val raw=input.nextString()
                return raw.toLong().also{require(raw==it.toString())}
            }
            fun fields(names:Set<String>,read:(String)->Unit) {
                val remaining=names.toMutableSet()
                input.beginObject()
                while(input.hasNext()){
                    val field=input.nextName()
                    require(remaining.remove(field))
                    read(field)
                }
                input.endObject()
                require(remaining.isEmpty())
            }
            fun account():GrantAccount {
                var id=""
                var owner=0
                var currency=""
                var status=""
                var balance=0L
                var role:GrantRole?=null
                fields(setOf("id","userId","currencyCode","currentBalance","status","share")){field->
                    when(field){
                        "id"->id=string()
                        "userId"->owner=number().also{require(it in 1L..Int.MAX_VALUE.toLong())}.toInt()
                        "currencyCode"->currency=string()
                        "currentBalance"->balance=number().also{require(it in -9007199254740991L..9007199254740991L)}
                        "status"->status=string()
                        "share"->fields(setOf("isOwner")){
                            require(input.peek()==JsonToken.BOOLEAN)
                            role=GrantRole(input.nextBoolean())
                        }
                    }
                }
                return GrantAccount(id,owner,currency,balance,status,requireNotNull(role))
            }
            val rows=mutableListOf<GrantAccount>()
            fields(setOf("status","response")){field->
                when(field){
                    "status"->require(string()=="success")
                    "response"->{
                        input.beginArray()
                        while(input.hasNext()){require(rows.size<2);rows.add(account())}
                        input.endArray()
                    }
                }
            }
            require(input.peek()==JsonToken.END_DOCUMENT)
            rows.toList()
        }
    }.getOrNull()
}
