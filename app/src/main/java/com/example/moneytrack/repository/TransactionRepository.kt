//TransactionRepository
package com.example.moneytrack.repository

import com.example.moneytrack.model.Transaction
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source

class TransactionRepository {
    private val db = FirebaseFirestore.getInstance()

    private fun col() = db.collection("users")
        .document(FirebaseAuth.getInstance().currentUser?.uid ?: "guest")
        .collection("transactions")

    fun listen(onResult: (List<Transaction>) -> Unit): ListenerRegistration =
        col().addSnapshotListener { snap, _ ->
            val list = snap?.documents?.mapNotNull { d ->
                d.toObject(Transaction::class.java)?.copy(id = d.id)
            } ?: emptyList()
            onResult(list)
        }

    fun add(t: Transaction, onDone: (Boolean) -> Unit) {
        val doc = col().document()
        doc.set(t.copy(id = doc.id, createdAt = System.currentTimeMillis()))
            .addOnSuccessListener { onDone(true) }
            .addOnFailureListener { onDone(false) }
    }

    fun update(t: Transaction) {
        col().document(t.id).set(t)
    }

    fun delete(id: String) {
        col().document(id).delete()
    }

    // อ่านรายการที่ค้างในแคชของเครื่อง แล้วเขียนขึ้น Firestore (ไม่เกิน 500 รายการ/บัญชี)
    fun pushCacheToServer(onDone: (Int, String?) -> Unit) {
        val c = col()
        android.util.Log.d("FS", "push: เริ่ม path=${c.path}") // ★
        c.get(Source.CACHE)
            .addOnSuccessListener { snap ->
                android.util.Log.d("FS", "push: แคชมี ${snap.size()} รายการ") // ★
                if (snap.isEmpty) {
                    onDone(0, null)
                    return@addOnSuccessListener
                }
                val batch = db.batch()
                snap.documents.forEach { d ->
                    batch.set(c.document(d.id), d.data ?: emptyMap<String, Any>())
                }
                batch.commit()
                    .addOnSuccessListener {
                        android.util.Log.d("FS", "push: commit สำเร็จ") // ★
                        onDone(snap.size(), null)
                    }
                    .addOnFailureListener {
                        android.util.Log.e("FS", "push: commit ล้มเหลว ${it.message}") // ★
                        onDone(0, it.message)
                    }
            }
            .addOnFailureListener {
                android.util.Log.e("FS", "push: อ่านแคชล้มเหลว ${it.message}") // ★
                onDone(0, it.message)
            }
    }
}