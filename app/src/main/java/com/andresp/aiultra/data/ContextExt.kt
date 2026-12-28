package com.andresp.aiultra.data

import android.content.Context

inline fun <reified T : Any> Context.service(): T = getSystemService(T::class.java)!!
