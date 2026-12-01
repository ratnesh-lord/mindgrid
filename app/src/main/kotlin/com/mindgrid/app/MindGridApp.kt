package com.mindgrid.app

import android.app.Application
import com.mindgrid.app.data.SkeletonDatabase

class MindGridApp : Application() {
    val database: SkeletonDatabase by lazy { SkeletonDatabase.create(this) }
}
