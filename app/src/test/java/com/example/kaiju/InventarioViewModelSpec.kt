package com.example.kaiju

import com.example.kaiju.database.MovimientoDao
import com.example.kaiju.database.ProductoDao
import com.example.kaiju.model.FormularioMovimientoEstado
import com.example.kaiju.model.FormularioProductoEstado
import com.example.kaiju.model.Movimiento
import com.example.kaiju.model.Producto
import com.example.kaiju.model.TipoMovimiento
import com.example.kaiju.repository.InventarioRepository
import com.example.kaiju.viewmodel.InventarioViewModel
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

// ViewModel + repositorio real + DAOs falsos: sirve para probar el recorrido completo de un movimiento
private class Entorno(
    val vm: InventarioViewModel,
    val productoGuardado: CapturingSlot<Producto>,
    val movimientoGuardado: CapturingSlot<Movimiento>
)

// "productos" usa WhileSubscribed: hay que suscribirse para que tenga valor
@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.cargarProductos(vm: InventarioViewModel) {
    backgroundScope.launch { vm.productos.collect { } }
    advanceUntilIdle()
}

@OptIn(ExperimentalCoroutinesApi::class)
class InventarioViewModelSpec : FunSpec({

    val dispatcher = StandardTestDispatcher()
    beforeTest { Dispatchers.setMain(dispatcher) }
    afterTest { Dispatchers.resetMain() }

    val guitarra = Producto(
        codigo = "GUI-001", nombre = "Guitarra", descripcion = "", categoria = "Instrumentos",
        tipo = "Cuerdas", precio = 150000, stockActual = 5, stockMinimo = 2
    )

    // Repositorio doble: responde lo que el ViewModel pide al crearse (init, productos, movimientos)
    fun crearRepo(
        productos: List<Producto> = emptyList(),
        movimientos: List<Movimiento> = emptyList()
    ): InventarioRepository {
        val repo = mockk<InventarioRepository>()
        every { repo.productos } returns flowOf(productos)
        every { repo.movimientos } returns flowOf(movimientos)
        coEvery { repo.precargarDatosSiEstaVacia() } just Runs
        return repo
    }

    fun crearEntorno(producto: Producto? = guitarra): Entorno {
        val productoDao = mockk<ProductoDao>()
        val movimientoDao = mockk<MovimientoDao>()
        every { productoDao.obtenerTodos() } returns flowOf(emptyList())
        every { movimientoDao.obtenerTodos() } returns flowOf(emptyList())
        coEvery { productoDao.contarProductos() } returns 1
        coEvery { productoDao.obtenerPorCodigo(any()) } returns producto
        val productoGuardado = slot<Producto>()
        val movimientoGuardado = slot<Movimiento>()
        coEvery {
            movimientoDao.registrarMovimientoConStock(capture(productoGuardado), capture(movimientoGuardado))
        } just Runs
        val vm = InventarioViewModel(InventarioRepository(productoDao, movimientoDao))
        return Entorno(vm, productoGuardado, movimientoGuardado)
    }

    fun completarProductoValido(vm: InventarioViewModel, codigo: String = "GUI-002") {
        vm.actualizarCodigo(codigo)
        vm.actualizarNombre("Bajo eléctrico")
        vm.actualizarCategoria("Instrumentos")
        vm.actualizarPrecio("200000")
        vm.actualizarStockMinimo("2")
    }

    fun completarMovimiento(
        vm: InventarioViewModel,
        tipo: TipoMovimiento,
        cantidad: String,
        motivo: String = ""
    ) {
        vm.actualizarCodigoProductoMovimiento("GUI-001")
        vm.actualizarTipoMovimiento(tipo)
        vm.actualizarCantidadMovimiento(cantidad)
        vm.actualizarMotivoMovimiento(motivo)
    }

    // ---------- Inicio ----------

    test("al crearse, el ViewModel precarga los datos de prueba una sola vez") {
        runTest(dispatcher) {
            val repo = crearRepo()
            InventarioViewModel(repo)
            advanceUntilIdle()

            coVerify(exactly = 1) { repo.precargarDatosSiEstaVacia() }
        }
    }

    test("los productos y movimientos del repositorio llegan al estado del ViewModel") {
        runTest(dispatcher) {
            val movimientos = listOf(
                Movimiento(
                    id = 1, codigoProducto = "GUI-001", tipo = TipoMovimiento.ENTRADA, cantidad = 3,
                    motivo = "", fecha = "2026-12-08 10:00", usuario = "test"
                )
            )
            val vm = InventarioViewModel(crearRepo(listOf(guitarra), movimientos))
            cargarProductos(vm)

            vm.productos.value shouldBe listOf(guitarra)
            vm.movimientos.value shouldBe movimientos
        }
    }

    // ---------- Formulario de producto: RN-02 (código único) y RN-03 (precio mayor a cero) ----------

    test("RN-02: un código vacío se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarProductoValido(vm, codigo = "")

            vm.validarFormulario() shouldBe false
            vm.estadoFormulario.value.errores.errorCodigo shouldBe "El código es obligatorio"
        }
    }

    test("RN-02: un código repetido se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo(listOf(guitarra)))
            cargarProductos(vm)
            completarProductoValido(vm, codigo = "GUI-001")

            vm.validarFormulario() shouldBe false
            vm.estadoFormulario.value.errores.errorCodigo shouldBe "Ese código ya existe"
        }
    }

    test("RN-02: un código repetido con espacios alrededor también se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo(listOf(guitarra)))
            cargarProductos(vm)
            completarProductoValido(vm, codigo = "  GUI-001  ")

            vm.validarFormulario() shouldBe false
            vm.estadoFormulario.value.errores.errorCodigo shouldBe "Ese código ya existe"
        }
    }

    test("RN-02: al editar un producto, su propio código no cuenta como repetido") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo(listOf(guitarra)))
            cargarProductos(vm)

            vm.cargarProductoParaEdicion("GUI-001")

            vm.estadoFormulario.value.esEdicion shouldBe true
            vm.estadoFormulario.value.nombre shouldBe "Guitarra"
            vm.validarFormulario() shouldBe true
        }
    }

    test("cargar para edición un código que no existe no cambia el formulario") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo(listOf(guitarra)))
            cargarProductos(vm)

            vm.cargarProductoParaEdicion("NO-EXISTE")

            vm.estadoFormulario.value shouldBe FormularioProductoEstado()
        }
    }

    test("RN-03: un precio en cero se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            vm.actualizarCodigo("GUI-001")
            vm.actualizarNombre("Guitarra")
            vm.actualizarCategoria("Instrumentos")
            vm.actualizarPrecio("0")
            vm.actualizarStockMinimo("2")

            val valido = vm.validarFormulario()

            valido shouldBe false
            vm.estadoFormulario.value.errores.errorPrecio shouldBe "El precio debe ser mayor que cero"
        }
    }

    listOf(
        "-5" to "El precio debe ser mayor que cero",
        "abc" to "El precio debe ser un número entero",
        "" to "El precio debe ser un número entero"
    ).forEach { (valor, mensaje) ->
        test("RN-03: el precio '$valor' se rechaza con su mensaje") {
            runTest(dispatcher) {
                val vm = InventarioViewModel(crearRepo())
                completarProductoValido(vm)
                vm.actualizarPrecio(valor)

                vm.validarFormulario() shouldBe false
                vm.estadoFormulario.value.errores.errorPrecio shouldBe mensaje
            }
        }
    }

    test("un nombre de menos de 3 caracteres se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarProductoValido(vm)
            vm.actualizarNombre("ab")

            vm.validarFormulario() shouldBe false
            vm.estadoFormulario.value.errores.errorNombre shouldBe "El nombre debe tener al menos 3 caracteres"
        }
    }

    test("una categoría vacía se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarProductoValido(vm)
            vm.actualizarCategoria("")

            vm.validarFormulario() shouldBe false
            vm.estadoFormulario.value.errores.errorCategoria shouldBe "La categoría es obligatoria"
        }
    }

    test("un stock mínimo negativo se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarProductoValido(vm)
            vm.actualizarStockMinimo("-1")

            vm.validarFormulario() shouldBe false
            vm.estadoFormulario.value.errores.errorStockMinimo shouldBe "El stock mínimo no puede ser negativo"
        }
    }

    test("un stock mínimo que no es número se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarProductoValido(vm)
            vm.actualizarStockMinimo("poco")

            vm.validarFormulario() shouldBe false
            vm.estadoFormulario.value.errores.errorStockMinimo shouldBe "El stock mínimo debe ser un número entero"
        }
    }

    test("un formulario vacío marca todos los campos obligatorios") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())

            vm.validarFormulario() shouldBe false

            val errores = vm.estadoFormulario.value.errores
            errores.errorCodigo shouldBe "El código es obligatorio"
            errores.errorNombre shouldBe "El nombre debe tener al menos 3 caracteres"
            errores.errorCategoria shouldBe "La categoría es obligatoria"
            errores.errorPrecio shouldBe "El precio debe ser un número entero"
            errores.errorStockMinimo shouldBe "El stock mínimo debe ser un número entero"
        }
    }

    test("un formulario válido pasa la validación sin errores") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarProductoValido(vm)

            vm.validarFormulario() shouldBe true
            vm.estadoFormulario.value.errores.errorCodigo shouldBe null
            vm.estadoFormulario.value.errores.errorPrecio shouldBe null
        }
    }

    test("los campos del formulario de producto se actualizan en el estado") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())

            vm.actualizarCodigo("ABC-1")
            vm.actualizarNombre("Teclado")
            vm.actualizarDescripcion("Teclado de 61 teclas")
            vm.actualizarCategoria("Instrumentos")
            vm.actualizarTipo("Teclas")
            vm.actualizarPrecio("99000")
            vm.actualizarStockActual("4")
            vm.actualizarStockMinimo("1")
            vm.actualizarDetalle("Incluye atril")

            val estado = vm.estadoFormulario.value
            estado.codigo shouldBe "ABC-1"
            estado.nombre shouldBe "Teclado"
            estado.descripcion shouldBe "Teclado de 61 teclas"
            estado.categoria shouldBe "Instrumentos"
            estado.tipo shouldBe "Teclas"
            estado.precio shouldBe "99000"
            estado.stockActual shouldBe "4"
            estado.stockMinimo shouldBe "1"
            estado.detalle shouldBe "Incluye atril"
        }
    }

    test("preparar un producto nuevo limpia el formulario") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarProductoValido(vm)

            vm.prepararNuevoProducto()

            vm.estadoFormulario.value shouldBe FormularioProductoEstado()
        }
    }

    // ---------- Guardar producto ----------

    test("guardar un producto válido lo inserta recortado, limpia el formulario y devuelve true") {
        runTest(dispatcher) {
            val repo = crearRepo()
            coEvery { repo.insertarProducto(any()) } just Runs
            val vm = InventarioViewModel(repo)
            completarProductoValido(vm, codigo = "  GUI-002  ")
            vm.actualizarStockActual("7")

            val guardado = vm.guardarProducto()
            advanceUntilIdle()

            guardado shouldBe true
            coVerify(exactly = 1) {
                repo.insertarProducto(
                    match {
                        it.codigo == "GUI-002" && it.precio == 200000 &&
                                it.stockActual == 7 && it.stockMinimo == 2
                    }
                )
            }
            vm.estadoFormulario.value shouldBe FormularioProductoEstado()
        }
    }

    test("si no se indica el stock actual, el producto nuevo parte con stock cero") {
        runTest(dispatcher) {
            val repo = crearRepo()
            coEvery { repo.insertarProducto(any()) } just Runs
            val vm = InventarioViewModel(repo)
            completarProductoValido(vm)

            vm.guardarProducto() shouldBe true
            advanceUntilIdle()

            coVerify(exactly = 1) { repo.insertarProducto(match { it.stockActual == 0 }) }
        }
    }

    test("guardar un producto inválido devuelve false y no inserta nada") {
        runTest(dispatcher) {
            val repo = crearRepo()
            val vm = InventarioViewModel(repo)
            completarProductoValido(vm)
            vm.actualizarPrecio("0")

            vm.guardarProducto() shouldBe false
            advanceUntilIdle()

            coVerify(exactly = 0) { repo.insertarProducto(any()) }
        }
    }

    test("actualizar la imagen de un producto existente lo vuelve a guardar con la foto nueva") {
        runTest(dispatcher) {
            val repo = crearRepo(listOf(guitarra))
            coEvery { repo.insertarProducto(any()) } just Runs
            val vm = InventarioViewModel(repo)
            cargarProductos(vm)

            vm.actualizarImagenProducto("GUI-001", "content://fotos/1")
            advanceUntilIdle()

            coVerify(exactly = 1) {
                repo.insertarProducto(guitarra.copy(imagenUri = "content://fotos/1"))
            }
        }
    }

    test("actualizar la imagen de un producto que no existe no guarda nada") {
        runTest(dispatcher) {
            val repo = crearRepo(listOf(guitarra))
            val vm = InventarioViewModel(repo)
            cargarProductos(vm)

            vm.actualizarImagenProducto("NO-EXISTE", "content://fotos/1")
            advanceUntilIdle()

            coVerify(exactly = 0) { repo.insertarProducto(any()) }
        }
    }

    // ---------- Formulario de movimiento: RN-04 (motivo en ajustes) y cantidades ----------

    test("RN-04: un ajuste sin motivo se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            vm.actualizarCodigoProductoMovimiento("GUI-001")
            vm.actualizarTipoMovimiento(TipoMovimiento.AJUSTE)
            vm.actualizarCantidadMovimiento("5")

            vm.validarFormularioMovimiento() shouldBe false
            vm.estadoFormularioMovimiento.value.errores.errorMotivo shouldBe
                    "El motivo es obligatorio para ajustes de stock"
        }
    }

    test("RN-04: un ajuste solo con espacios en el motivo también se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarMovimiento(vm, TipoMovimiento.AJUSTE, "5", motivo = "   ")

            vm.validarFormularioMovimiento() shouldBe false
        }
    }

    test("RN-04: un ajuste con motivo es válido") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            completarMovimiento(vm, TipoMovimiento.AJUSTE, "5", motivo = "Conteo físico")

            vm.validarFormularioMovimiento() shouldBe true
            vm.estadoFormularioMovimiento.value.errores.errorMotivo shouldBe null
        }
    }

    test("RN-04: una entrada y una salida no necesitan motivo") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())

            completarMovimiento(vm, TipoMovimiento.ENTRADA, "5")
            vm.validarFormularioMovimiento() shouldBe true

            completarMovimiento(vm, TipoMovimiento.SALIDA_VENTA, "1")
            vm.validarFormularioMovimiento() shouldBe true
        }
    }

    test("un movimiento sin producto seleccionado se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            vm.actualizarCantidadMovimiento("5")

            vm.validarFormularioMovimiento() shouldBe false
            vm.estadoFormularioMovimiento.value.errores.errorProducto shouldBe "Debe seleccionar un producto"
        }
    }

    test("una cantidad vacía se rechaza") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            vm.actualizarCodigoProductoMovimiento("GUI-001")

            vm.validarFormularioMovimiento() shouldBe false
            vm.estadoFormularioMovimiento.value.errores.errorCantidad shouldBe "La cantidad es obligatoria"
        }
    }

    listOf("0", "-3", "abc", "2.5").forEach { cantidad ->
        test("la cantidad '$cantidad' se rechaza por no ser un entero mayor a cero") {
            runTest(dispatcher) {
                val vm = InventarioViewModel(crearRepo())
                completarMovimiento(vm, TipoMovimiento.ENTRADA, cantidad)

                vm.validarFormularioMovimiento() shouldBe false
                vm.estadoFormularioMovimiento.value.errores.errorCantidad shouldBe
                        "La cantidad debe ser un entero mayor a cero"
            }
        }
    }

    test("al corregir un campo del movimiento se borra su error") {
        runTest(dispatcher) {
            val vm = InventarioViewModel(crearRepo())
            vm.actualizarTipoMovimiento(TipoMovimiento.AJUSTE)
            vm.validarFormularioMovimiento() shouldBe false

            vm.actualizarCodigoProductoMovimiento("GUI-001")
            vm.estadoFormularioMovimiento.value.errores.errorProducto shouldBe null

            vm.actualizarCantidadMovimiento("5")
            vm.estadoFormularioMovimiento.value.errores.errorCantidad shouldBe null

            vm.actualizarMotivoMovimiento("Conteo")
            vm.estadoFormularioMovimiento.value.errores.errorMotivo shouldBe null
        }
    }

    // ---------- Guardar movimiento (recorrido completo con repositorio real) ----------

    test("guardar un movimiento inválido no llama al repositorio") {
        runTest(dispatcher) {
            val repo = crearRepo()
            val vm = InventarioViewModel(repo)
            completarMovimiento(vm, TipoMovimiento.AJUSTE, "5") // falta el motivo
            var exito = false

            vm.guardarMovimiento { exito = true }
            advanceUntilIdle()

            exito shouldBe false
            coVerify(exactly = 0) { repo.registrarMovimiento(any()) }
        }
    }

    test("guardar una entrada válida suma el stock, avisa el éxito y limpia el formulario") {
        runTest(dispatcher) {
            val entorno = crearEntorno()
            completarMovimiento(entorno.vm, TipoMovimiento.ENTRADA, "10")
            var exito = false

            entorno.vm.guardarMovimiento(usuario = "Carla") { exito = true }
            advanceUntilIdle()

            exito shouldBe true
            entorno.productoGuardado.captured.stockActual shouldBe 15
            entorno.movimientoGuardado.captured.usuario shouldBe "Carla"
            entorno.movimientoGuardado.captured.tipo shouldBe TipoMovimiento.ENTRADA
            entorno.vm.estadoFormularioMovimiento.value shouldBe FormularioMovimientoEstado()
        }
    }

    test("el movimiento guardado lleva la fecha con formato y el usuario Sistema por defecto") {
        runTest(dispatcher) {
            val entorno = crearEntorno()
            completarMovimiento(entorno.vm, TipoMovimiento.ENTRADA, "1")

            entorno.vm.guardarMovimiento()
            advanceUntilIdle()

            entorno.movimientoGuardado.captured.usuario shouldBe "Sistema"
            Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""")
                .matches(entorno.movimientoGuardado.captured.fecha) shouldBe true
        }
    }

    test("un ajuste con motivo fija el stock y guarda el motivo recortado") {
        runTest(dispatcher) {
            val entorno = crearEntorno()
            completarMovimiento(entorno.vm, TipoMovimiento.AJUSTE, "12", motivo = "  Conteo físico  ")

            entorno.vm.guardarMovimiento()
            advanceUntilIdle()

            entorno.productoGuardado.captured.stockActual shouldBe 12
            entorno.movimientoGuardado.captured.motivo shouldBe "Conteo físico"
        }
    }

    test("RN-01: una salida mayor al stock se rechaza, muestra el error y no guarda nada") {
        runTest(dispatcher) {
            val entorno = crearEntorno()
            completarMovimiento(entorno.vm, TipoMovimiento.SALIDA_VENTA, "10")
            var exito = false

            entorno.vm.guardarMovimiento { exito = true }
            advanceUntilIdle()

            exito shouldBe false
            entorno.movimientoGuardado.isCaptured shouldBe false
            val errores = entorno.vm.estadoFormularioMovimiento.value.errores
            errores.errorCantidad shouldContain "bajo cero"
            errores.errorGeneral shouldBe errores.errorCantidad
        }
    }

    test("RN-01: una salida por consumo válida resta el stock") {
        runTest(dispatcher) {
            val entorno = crearEntorno()
            completarMovimiento(entorno.vm, TipoMovimiento.SALIDA_CONSUMO, "3")

            entorno.vm.guardarMovimiento()
            advanceUntilIdle()

            entorno.productoGuardado.captured.stockActual shouldBe 2
        }
    }

    test("un movimiento de un producto inexistente muestra el error del repositorio") {
        runTest(dispatcher) {
            val entorno = crearEntorno(producto = null)
            completarMovimiento(entorno.vm, TipoMovimiento.ENTRADA, "1")

            entorno.vm.guardarMovimiento()
            advanceUntilIdle()

            entorno.movimientoGuardado.isCaptured shouldBe false
            entorno.vm.estadoFormularioMovimiento.value.errores.errorGeneral shouldBe "Producto no encontrado"
        }
    }
})