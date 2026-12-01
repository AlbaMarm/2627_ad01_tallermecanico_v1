package org.iesalandalus.programacion.tallermecanico.modelo.negocio.mysql;

import org.iesalandalus.programacion.tallermecanico.modelo.TallerMecanicoExcepcion;
import org.iesalandalus.programacion.tallermecanico.modelo.dominio.Cliente;
import org.iesalandalus.programacion.tallermecanico.modelo.negocio.IClientes;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Clientes implements IClientes {
    private static Clientes instancia;
    private Connection conexion;

    private Clientes() {
        // La conexión se abre en comenzar()
    }

    static Clientes getInstancia() {
        if (instancia == null) {
            instancia = new Clientes();
        }
        return instancia;
    }

    @Override
    public void comenzar() {
        conexion = MySQL.establecerConexion();
    }

    @Override
    public void terminar() {
        MySQL.cerrarConexion();
    }

    @Override
    public List<Cliente> get() {
        // Lista de clientes
        List<Cliente> clientes = new ArrayList<>();

        // consulta para traer clientes
        String sql = "SELECT nombre, dni, telefono FROM clientes";

        // preparamos y ejecutamos la consulta
        try(PreparedStatement sentencia = conexion.prepareStatement(sql);
            ResultSet filas = sentencia.executeQuery()) {

            // recorro filas y las convierto en cliente
            while (filas.next()){
                String nombre = filas.getString("nombre");
                String dni = filas.getString("dni");
                String telefono = filas.getString("telefono");
                clientes.add(new Cliente(nombre, dni, telefono)); // a la lista
            }

            // como try with resources no hace falta cerrar el PS y el RS

        } catch (SQLException e) {
            throw new IllegalStateException("No se han podido leer los clientes del SGBD: " + e.getMessage());
        }
        return clientes;
    }

    @Override
    public void insertar(Cliente cliente) throws TallerMecanicoExcepcion {
        // valido primero
        Objects.requireNonNull(cliente, "No es posible insertar un cliente nulo.");

        // comprobar que no existe
        if(buscar(cliente) != null){
            throw new TallerMecanicoExcepcion("Ya existe un cliente con ese DNI.");
        }

        // consulta con ? para darle valores luego
        String sql = "INSERT INTO clientes (dni, nombre, telefono) VALUES (?, ?, ?)";

        try(PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            // valor del ? a cada uno en orden
            sentencia.setString(1, cliente.getDni());
            sentencia.setString(2, cliente.getNombre());
            sentencia.setString(3, cliente.getTelefono());

            sentencia.executeUpdate();

        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido insertar el cliente: " + e.getMessage());
        }

    }

    @Override
    public Cliente modificar(Cliente cliente, String nombre, String telefono) throws TallerMecanicoExcepcion {
        // valido primero
        Objects.requireNonNull(cliente, "No es posible modificar un cliente nulo.");

        // compruebo que existe
        Cliente clienteFound = buscar(cliente);
        if (clienteFound == null){
            throw new TallerMecanicoExcepcion("No existe un cliente con ese DNI.");
        }

        // cambio el objeto, los setters validan y lanzan excepción si es incorrecto
        if (nombre != null && !nombre.isBlank()) {
            clienteFound.setNombre(nombre);
        }
        if (telefono != null && !telefono.isBlank()) {
            clienteFound.setTelefono(telefono);
        }

        // guardo los datos del objeto con ese dni, luego relleno ?
        String sql = "UPDATE clientes SET nombre = ?, telefono = ? WHERE dni = ?";

        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setString(1, clienteFound.getNombre());
            sentencia.setString(2, clienteFound.getTelefono());
            sentencia.setString(3, clienteFound.getDni()); // seguir orden de consulta

            sentencia.executeUpdate();
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido modificar el cliente: " + e.getMessage());
        }

        return clienteFound;
    }

    @Override
    public Cliente buscar(Cliente cliente) {
        // valido primero
        Objects.requireNonNull(cliente, "No es posible buscar un cliente nulo.");

        Cliente clienteFound = null;

        // consulta con ? para darle valor luego
        String sql = "SELECT nombre, dni, telefono FROM clientes WHERE dni = ?";

        try(PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            // valor del ?
            sentencia.setString(1, cliente.getDni());

            // ejecuto y resultado
            try(ResultSet filas = sentencia.executeQuery()){
                if(filas.next()){
                    String nombre = filas.getString("nombre");
                    String dni = filas.getString("dni");
                    String telefono = filas.getString("telefono");
                    clienteFound = new Cliente(nombre, dni, telefono); // cliente encontrado :)
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido buscar el cliente: " + e.getMessage());
        }

        return clienteFound;
    }

    @Override
    public void borrar(Cliente cliente) throws TallerMecanicoExcepcion {
        // valido primero
        Objects.requireNonNull(cliente, "No es posible borrar un cliente nulo.");

        // comprobar que existe
        if(buscar(cliente) == null){
            throw new TallerMecanicoExcepcion("No existe un cliente con ese DNI.");
        }

        // COMPROBAR que no tiene trabajos (lo pone en la tarea)
        String sqlTrabajos = "SELECT COUNT(*) FROM trabajos WHERE cliente = ?";

        try (PreparedStatement sentencia = conexion.prepareStatement(sqlTrabajos)) {
            // valor del ?
            sentencia.setString(1, cliente.getDni());

            try(ResultSet filas = sentencia.executeQuery()) {
                filas.next();
                // comprobar que si tiene trabajos no se puede borrar
                if(filas.getInt(1) > 0){ // sí tiene 1 o más trabajos no borrar
                    throw new TallerMecanicoExcepcion("No se puede borrar el cliente porque tiene trabajos asociados.");
                }
            }
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido comprobar si el cliente tiene o no trabajos: " + e.getMessage());
        }

        // ahora borrar
        String sql = "DELETE FROM clientes WHERE dni = ?";

        try (PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setString(1, cliente.getDni());
            sentencia.executeUpdate();

        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido borrar el cliente: " + e.getMessage());
        }

    }
}
