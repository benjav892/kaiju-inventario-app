package com.example.kaiju

import com.example.kaiju.database.MovimientoDao
import com.example.kaiju.database.ProductoDao
import com.example.kaiju.model.Movimiento
import com.example.kaiju.model.Producto
import com.example.kaiju.model.TipoMovimiento
import com.example.kaiju.repository.DatosDePrueba
import com.example.kaiju.repository.InventarioRepository
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.CapturingSlot
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

class InventarioRepositorySpec : FunSpec({

    // producto base: stock 5, mínimo 2
    val guitarra = Producto(
        codigo = "GUI-001", nombre = "Guitarra", descripcion = "", categoria = "Instrumentos",
        tipo = "Cuerdas", precio = 150000, stockActual = 5, stockMinimo = 2
    )

    fun movimiento(
        tipo: TipoMovimiento,
        cantidad: Int,
        codigo: String = "GUI-001",
        motivo: String = ""
    ) = Movimiento(
        codigoProducto = codigo, tipo = tipo, cantidad = cantidad,
        motivo = motivo, fecha = "2026-12-08 10:00", usuario = "test"
    )

    // DAOs dobles: la prueba no usa Room ni emulador
    fun crearDaos(
        producto: Producto? = guitarra,
        productos: List<Producto> = emptyList(),
        movimientos: List<Movimiento> = emptyList()
    ): Pair<ProductoDao, MovimientoDao> {
        val productoDao = mockk<ProductoDao>()
        val movimientoDao = mockk<MovimientoDao>()
        every { productoDao.obtenerTodos() } returns flowOf(productos)
        every { movimientoDao.obtenerTodos() } returns flowOf(movimientos)
        coEvery { productoDao.obtenerPorCodigo(any()) } returns producto
        return productoDao to movimientoDao
    }

    // captura el producto y el movimiento que el repositorio guarda en la transacción
    fun capturarGuardado(movimientoDao: MovimientoDao): Pair<CapturingSlot<Producto>, CapturingSlot<Movimiento>> {
        val productoGuardado = slot<Producto>()
        val movimientoGuardado = slot<Movimiento>()
        coEvery {
            movimientoDao.registrarMovimientoConStock(capture(productoGuardado), capture(movimientoGuardado))
        } just Runs
        return productoGuardado to movimientoGuardado
    }

    // ---------- RN-01: una salida nunca deja el stock bajo cero ----------

    test("RN-01: una salida por venta mayor al stock se rechaza y no guarda nada") {
        val (productoDao, movimientoDao) = crearDaos()
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(movimiento(TipoMovimiento.SALIDA_VENTA, 10))

        resultado.isFailure shouldBe true
        resultado.exceptionOrNull()?.message shouldContain "bajo cero"
        coVerify(exactly = 0) { movimientoDao.registrarMovimientoConStock(any(), any()) }
    }

    test("RN-01: una salida por consumo mayor al stock también se rechaza e informa lo disponible") {
        val (productoDao, movimientoDao) = crearDaos()
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(movimiento(TipoMovimiento.SALIDA_CONSUMO, 6))

        resultado.isFailure shouldBe true
        resultado.exceptionOrNull()?.message shouldContain "Disponible: 5"
        coVerify(exactly = 0) { movimientoDao.registrarMovimientoConStock(any(), any()) }
    }

    test("RN-01: una salida igual al stock es válida y deja el stock en cero") {
        val (productoDao, movimientoDao) = crearDaos()
        val (productoGuardado, _) = capturarGuardado(movimientoDao)
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(movimiento(TipoMovimiento.SALIDA_VENTA, 5))

        resultado.isSuccess shouldBe true
        productoGuardado.captured.stockActual shouldBe 0
    }

    test("una salida menor al stock lo resta") {
        val (productoDao, movimientoDao) = crearDaos()
        val (productoGuardado, _) = capturarGuardado(movimientoDao)
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(movimiento(TipoMovimiento.SALIDA_CONSUMO, 3))

        resultado.isSuccess shouldBe true
        productoGuardado.captured.stockActual shouldBe 2
    }

    // ---------- Entradas y ajustes ----------

    test("una entrada suma al stock y se guarda junto con el movimiento") {
        val (productoDao, movimientoDao) = crearDaos()
        coEvery { movimientoDao.registrarMovimientoConStock(any(), any()) } just Runs
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(movimiento(TipoMovimiento.ENTRADA, 10))

        resultado.isSuccess shouldBe true
        coVerify(exactly = 1) {
            movimientoDao.registrarMovimientoConStock(match { it.stockActual == 15 }, any())
        }
    }

    test("un ajuste fija el stock al valor indicado") {
        val (productoDao, movimientoDao) = crearDaos()
        val (productoGuardado, _) = capturarGuardado(movimientoDao)
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(
            movimiento(TipoMovimiento.AJUSTE, 12, motivo = "Conteo físico")
        )

        resultado.isSuccess shouldBe true
        productoGuardado.captured.stockActual shouldBe 12
    }

    test("un ajuste a cero es válido") {
        val (productoDao, movimientoDao) = crearDaos()
        val (productoGuardado, _) = capturarGuardado(movimientoDao)
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(
            movimiento(TipoMovimiento.AJUSTE, 0, motivo = "Merma total")
        )

        resultado.isSuccess shouldBe true
        productoGuardado.captured.stockActual shouldBe 0
    }

    test("un ajuste negativo se rechaza y no guarda nada") {
        val (productoDao, movimientoDao) = crearDaos()
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(
            movimiento(TipoMovimiento.AJUSTE, -1, motivo = "Error de conteo")
        )

        resultado.isFailure shouldBe true
        resultado.exceptionOrNull()?.message shouldContain "bajo cero"
        coVerify(exactly = 0) { movimientoDao.registrarMovimientoConStock(any(), any()) }
    }

    // ---------- Ramas de error ----------

    test("un movimiento de un producto inexistente se rechaza") {
        val (productoDao, movimientoDao) = crearDaos(producto = null)
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(
            movimiento(TipoMovimiento.ENTRADA, 1, codigo = "NO-EXISTE")
        )

        resultado.isFailure shouldBe true
        resultado.exceptionOrNull()?.message shouldBe "Producto no encontrado"
        coVerify(exactly = 0) { movimientoDao.registrarMovimientoConStock(any(), any()) }
    }

    test("si la base de datos falla, el repositorio devuelve el error en vez de caerse") {
        val (productoDao, movimientoDao) = crearDaos()
        coEvery {
            movimientoDao.registrarMovimientoConStock(any(), any())
        } throws IllegalStateException("disco lleno")
        val repo = InventarioRepository(productoDao, movimientoDao)

        val resultado = repo.registrarMovimiento(movimiento(TipoMovimiento.ENTRADA, 1))

        resultado.isFailure shouldBe true
        resultado.exceptionOrNull()?.message shouldContain "Error al procesar la transacción"
        resultado.exceptionOrNull()?.message shouldContain "disco lleno"
    }

    // ---------- RN-05: el historial no se edita ni se borra ----------

    test("RN-05: el movimiento se guarda tal cual, en la misma transacción que el stock") {
        val (productoDao, movimientoDao) = crearDaos()
        val (_, movimientoGuardado) = capturarGuardado(movimientoDao)
        val repo = InventarioRepository(productoDao, movimientoDao)
        val original = movimiento(TipoMovimiento.ENTRADA, 4, motivo = "Compra a proveedor")

        repo.registrarMovimiento(original)

        movimientoGuardado.captured shouldBe original
        // el stock no se toca por otra vía: solo existe la transacción única
        coVerify(exactly = 0) { productoDao.actualizar(any()) }
        coVerify(exactly = 0) { productoDao.insertar(any()) }
    }

    test("RN-05: cada movimiento agrega un registro nuevo al historial") {
        val (productoDao, movimientoDao) = crearDaos()
        coEvery { movimientoDao.registrarMovimientoConStock(any(), any()) } just Runs
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.registrarMovimiento(movimiento(TipoMovimiento.ENTRADA, 1))
        repo.registrarMovimiento(movimiento(TipoMovimiento.SALIDA_VENTA, 1))

        coVerify(exactly = 2) { movimientoDao.registrarMovimientoConStock(any(), any()) }
    }

    test("RN-05: no existe ninguna operación para editar o borrar movimientos") {
        val prohibidas = listOf("eliminar", "borrar", "delete", "editar")

        val metodosDao = MovimientoDao::class.java.declaredMethods.map { it.name.lowercase() }
        val metodosRepo = InventarioRepository::class.java.declaredMethods.map { it.name.lowercase() }

        metodosDao.none { nombre -> prohibidas.any { nombre.contains(it) } } shouldBe true
        metodosRepo.none { nombre ->
            nombre.contains("movimiento") && prohibidas.any { nombre.contains(it) }
        } shouldBe true
    }

    // ---------- RN-06: alerta cuando stock <= stock mínimo ----------

    test("RN-06: una salida que deja el stock igual al mínimo deja el producto en alerta") {
        val (productoDao, movimientoDao) = crearDaos()
        val (productoGuardado, _) = capturarGuardado(movimientoDao)
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.registrarMovimiento(movimiento(TipoMovimiento.SALIDA_VENTA, 3)) // 5 - 3 = 2 = mínimo

        productoGuardado.captured.stockActual shouldBe 2
        (productoGuardado.captured.stockActual <= productoGuardado.captured.stockMinimo) shouldBe true
    }

    test("RN-06: una salida que deja el stock sobre el mínimo no genera alerta") {
        val (productoDao, movimientoDao) = crearDaos()
        val (productoGuardado, _) = capturarGuardado(movimientoDao)
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.registrarMovimiento(movimiento(TipoMovimiento.SALIDA_VENTA, 2)) // 5 - 2 = 3 > 2

        (productoGuardado.captured.stockActual <= productoGuardado.captured.stockMinimo) shouldBe false
    }

    // ---------- Precarga y acceso a datos ----------

    test("precarga los datos de prueba cuando la base está vacía") {
        val (productoDao, movimientoDao) = crearDaos()
        coEvery { productoDao.contarProductos() } returns 0
        coEvery { productoDao.insertarTodos(any()) } just Runs
        coEvery { movimientoDao.insertarTodos(any()) } just Runs
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.precargarDatosSiEstaVacia()

        coVerify(exactly = 1) { productoDao.insertarTodos(DatosDePrueba.productosIniciales) }
        coVerify(exactly = 1) { movimientoDao.insertarTodos(DatosDePrueba.movimientosIniciales) }
    }

    test("no precarga datos si la base ya tiene productos") {
        val (productoDao, movimientoDao) = crearDaos()
        coEvery { productoDao.contarProductos() } returns 12
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.precargarDatosSiEstaVacia()

        coVerify(exactly = 0) { productoDao.insertarTodos(any()) }
        coVerify(exactly = 0) { movimientoDao.insertarTodos(any()) }
    }

    test("insertar y actualizar un producto delegan en el DAO") {
        val (productoDao, movimientoDao) = crearDaos()
        coEvery { productoDao.insertar(any()) } just Runs
        coEvery { productoDao.actualizar(any()) } just Runs
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.insertarProducto(guitarra)
        repo.actualizarProducto(guitarra.copy(precio = 160000))

        coVerify(exactly = 1) { productoDao.insertar(guitarra) }
        coVerify(exactly = 1) { productoDao.actualizar(guitarra.copy(precio = 160000)) }
    }

    test("busca un producto por código") {
        val (productoDao, movimientoDao) = crearDaos()
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.obtenerProductoPorCodigo("GUI-001") shouldBe guitarra
    }

    test("expone los productos y los movimientos que entrega Room") {
        val movimientos = listOf(movimiento(TipoMovimiento.ENTRADA, 3))
        val (productoDao, movimientoDao) = crearDaos(productos = listOf(guitarra), movimientos = movimientos)
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.productos.first() shouldBe listOf(guitarra)
        repo.movimientos.first() shouldBe movimientos
    }

    test("el historial de un producto llega en el orden que entrega el DAO (más reciente primero)") {
        val (productoDao, movimientoDao) = crearDaos()
        val reciente = movimiento(TipoMovimiento.SALIDA_VENTA, 1).copy(id = 2)
        val antiguo = movimiento(TipoMovimiento.ENTRADA, 10).copy(id = 1)
        every { movimientoDao.obtenerPorProducto("GUI-001") } returns flowOf(listOf(reciente, antiguo))
        val repo = InventarioRepository(productoDao, movimientoDao)

        repo.obtenerMovimientosPorProducto("GUI-001").first() shouldBe listOf(reciente, antiguo)
    }
})