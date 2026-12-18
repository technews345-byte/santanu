package com.priceraahi.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.priceraahi.app.container
import com.priceraahi.app.core.Availability
import com.priceraahi.app.data.Outcome
import com.priceraahi.app.data.TrackedProduct
import com.priceraahi.app.data.db.AlertEventEntity
import com.priceraahi.app.data.remote.CompareOut
import com.priceraahi.app.data.remote.PriceRaahiApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    val repo = c.repository
    val settings = c.settings

    val tracked: StateFlow<List<TrackedProduct>> = repo.observeTracked().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val alerts: StateFlow<List<AlertEventEntity>> = repo.observeAlerts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()
    private val _openProduct = MutableSharedFlow<Long>(extraBufferCapacity = 2)
    val openProduct = _openProduct.asSharedFlow()

    val busy = MutableStateFlow(false)
    val compare = MutableStateFlow<Pair<Long, Outcome<CompareOut>>?>(null)

    private fun say(m: String) { _messages.tryEmit(m) }

    fun trackLink(text: String) = viewModelScope.launch {
        busy.value = true
        when (val r = repo.trackLink(text)) {
            is Outcome.Ok -> { _openProduct.tryEmit(r.value); say("Product added.") }
            is Outcome.Failed -> say(r.message)
        }
        busy.value = false
    }

    fun refresh(id: Long) = viewModelScope.launch { busy.value = true; say(repo.refresh(id)); busy.value = false }
    fun addManualPrice(id: Long, price: Double, mrp: Double?, inStock: Boolean) = viewModelScope.launch {
        repo.addManualPrice(id, price, mrp, if (inStock) Availability.IN_STOCK else Availability.OUT_OF_STOCK); say("Price saved.")
    }
    fun setTarget(id: Long, target: Double?) = viewModelScope.launch { say(repo.setTarget(id, target)) }
    fun setAlerts(id: Long, on: Boolean) = viewModelScope.launch { repo.setAlertsEnabled(id, on) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id); say("Product removed.") }
    fun loadCompare(id: Long) = viewModelScope.launch { busy.value = true; compare.value = id to repo.compare(id); busy.value = false }
    fun markAlertsRead() = viewModelScope.launch { repo.markAlertsRead() }
    fun deleteEverything() = viewModelScope.launch { say(repo.deleteEverything()) }

    fun testServer(url: String) = viewModelScope.launch {
        busy.value = true
        runCatching { PriceRaahiApi.create(url).stores() }
            .onSuccess { s -> settings.setServerUrl(url); say("Connected. Automatic prices: " + s.filter { it.automated }.joinToString { it.name }.ifEmpty { "none configured on the server yet" }) }
            .onFailure { say("Could not connect: ${it.message}") }
        busy.value = false
    }
}
