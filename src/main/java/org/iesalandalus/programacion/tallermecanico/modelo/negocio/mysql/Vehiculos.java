package org.iesalandalus.programacion.tallermecanico.modelo.negocio.mysql;

import org.iesalandalus.programacion.tallermecanico.modelo.TallerMecanicoExcepcion;
import org.iesalandalus.programacion.tallermecanico.modelo.dominio.Vehiculo;
import org.iesalandalus.programacion.tallermecanico.modelo.negocio.IVehiculos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Vehiculos implements IVehiculos {
    private static Vehiculos instancia;
    private Connection conexion;

    private Vehiculos(){
        // La conexión se abre en comenzar()
    }

    static Vehiculos getInstancia() {
        if (instancia == null) {
            instancia = new Vehiculos();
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
    public List<Vehiculo> get() {
        // Lista de vehiculos
        List<Vehiculo> vehiculos = new ArrayList<>();

        // consulta traer vehiculos
        String sql = "SELECT marca, modelo, matricula FROM vehiculos";

        try (PreparedStatement sentencia = conexion.prepareStatement(sql);
             ResultSet filas = sentencia.executeQuery()){

            // recorro filas y las añado a la lista
            while(filas.next()){
                String marca = filas.getString("marca");
                String modelo = filas.getString("modelo");
                String matricula = filas.getString("matricula");
                vehiculos.add(new Vehiculo(marca, modelo, matricula));
            }

        } catch (SQLException e) {
            throw new IllegalStateException("No se han podido leer los vehiculos del SGBD: " + e.getMessage());
        }

        return vehiculos;
    }

    @Override
    public void insertar(Vehiculo vehiculo) throws TallerMecanicoExcepcion {
        // valido primero
        Objects.requireNonNull(vehiculo, "No es posible insertar un vehiculo nulo.");

        // Comprobar que no existe
        if(buscar(vehiculo) != null){
            throw new TallerMecanicoExcepcion("Ya existe un vehiculo con esa matricula.");
        }

        // consulta
        String sql = "INSERT INTO vehiculos (matricula, marca, modelo) VALUES (?, ?, ?)";

        try(PreparedStatement sentencia = conexion.prepareStatement(sql)){
            // valores de ?
            sentencia.setString(1, vehiculo.matricula());
            sentencia.setString(2, vehiculo.marca());
            sentencia.setString(3, vehiculo.modelo());

            sentencia.executeUpdate();
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido insertar el vehiculo: " + e.getMessage());
        }
    }

    @Override
    public Vehiculo buscar(Vehiculo vehiculo) {
        // valido primero
        Objects.requireNonNull(vehiculo, "No es posible buscar un vehiculo nulo.");

        Vehiculo vehiculoFound = null;

        String sql = "SELECT marca, modelo, matricula FROM vehiculos WHERE matricula = ?";

        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            // valor de ?
            sentencia.setString(1, vehiculo.matricula());

            // ejecuto y resultado
            try(ResultSet filas = sentencia.executeQuery()){
                if(filas.next()){
                    String marca = filas.getString("marca");
                    String modelo = filas.getString("modelo");
                    String matricula = filas.getString("matricula");
                    vehiculoFound = new Vehiculo(marca, modelo, matricula);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido buscar el vehiculo: " + e.getMessage());
        }
        return vehiculoFound;
    }

    @Override
    public void borrar(Vehiculo vehiculo) throws TallerMecanicoExcepcion {
        // valido primero
        Objects.requireNonNull(vehiculo, "No es posible borrar un vehiculo nulo.");

        // comprobar que existe
        if(buscar(vehiculo) == null){
            throw new TallerMecanicoExcepcion("No existe un vehiculo con esa matricula.");
        }

        // COMPROBAR que no tiene trabajos asociados
        String sqlTrabajos = "SELECT COUNT(*) FROM trabajos WHERE vehiculo = ?";
        try (PreparedStatement sentencia = conexion.prepareStatement(sqlTrabajos)) {
            // valor del ?
            sentencia.setString(1, vehiculo.matricula());

            try(ResultSet filas = sentencia.executeQuery()) {
                filas.next();
                if(filas.getInt(1) > 0){
                    throw new TallerMecanicoExcepcion("No se puede borrar el vehiculo porque tiene trabajos asociados.");
                }
            }

        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido comprobar si el vehiculo tiene o no trabajos: " + e.getMessage());
        }

        // ahora borrar vehiculos
        String sql = "DELETE FROM vehiculos WHERE matricula = ?";

        try(PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setString(1, vehiculo.matricula());
            sentencia.executeUpdate();

        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido borrar el vehiculo: " + e.getMessage());
        }
    }
}
