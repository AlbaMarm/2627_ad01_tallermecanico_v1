package org.iesalandalus.programacion.tallermecanico.modelo.negocio.mysql;

import org.iesalandalus.programacion.tallermecanico.modelo.TallerMecanicoExcepcion;
import org.iesalandalus.programacion.tallermecanico.modelo.dominio.*;
import org.iesalandalus.programacion.tallermecanico.modelo.negocio.ITrabajos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
import java.sql.Date;

public class Trabajos implements ITrabajos {
    private static Trabajos instancia;
    private Connection conexion;

    private Trabajos(){
        // conexion comienza en crear conexion
    }

    static Trabajos getInstancia(){
        if(instancia == null){
            instancia = new Trabajos();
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

    // método externo al diagrama, conviette fila actual del ResultSet en un obj Trabajo
    private Trabajo getTrabajo(ResultSet filas) throws SQLException {
        // cliente y vehículo a partir de dni y matricula
        Cliente cliente = Clientes.getInstancia().buscar(Cliente.get(filas.getString("cliente")));
        Vehiculo vehiculo = Vehiculos.getInstancia().buscar(Vehiculo.get(filas.getString("vehiculo")));
        LocalDate fechaInicio = filas.getDate("fechaInicio").toLocalDate();

        // creo revision o mecanico según tipo
        Trabajo trabajo;
        if (filas.getString("tipo").equals(TipoTrabajo.MECANICO.toString())){
            trabajo = new Mecanico(cliente, vehiculo, fechaInicio);
        } else {
            trabajo = new Revision(cliente, vehiculo, fechaInicio);
        }

        // horas, material y cierre del trabajo
        try{
            int horas = filas.getInt("horas");
            if(horas > 0){
                trabajo.anadirHoras(horas);
            }

            float precioMaterial = filas.getFloat("precioMaterial");
            if (trabajo instanceof Mecanico mecanico && precioMaterial > 0) {
                mecanico.anadirPrecioMaterial(precioMaterial);
            }

            Date fechaFin = filas.getDate("fechaFin");
            if (fechaFin != null) {
                trabajo.cerrar(fechaFin.toLocalDate());
            }

        } catch (TallerMecanicoExcepcion e) {
            throw new IllegalStateException("Los datos guardados del trabajo son inválidos: " + e.getMessage());
        }

        return trabajo;
    }

    @Override
    public List<Trabajo> get() {
        // lista trabajos
        List<Trabajo> trabajos = new ArrayList<>();
        String sql = "SELECT cliente, vehiculo, fechaInicio, fechaFin, horas, precioMaterial, tipo FROM trabajos";

        try(PreparedStatement sentencia = conexion.prepareStatement(sql);
            ResultSet filas = sentencia.executeQuery()){
            while (filas.next()){
                trabajos.add(getTrabajo(filas));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se pueden leer los trabajos del SGBD: " + e.getMessage());
        }
        return trabajos;
    }

    @Override
    public List<Trabajo> get(Cliente cliente) {
        // valido no nulo
        Objects.requireNonNull(cliente, "El cliente no puede ser nulo.");
        List<Trabajo> trabajosCliente = new ArrayList<>();
        String sql = "SELECT cliente, vehiculo, fechaInicio, fechaFin, horas, precioMaterial, tipo FROM trabajos WHERE cliente = ?";

        // consigo el dni del cliente y le añado el trabajo
        try(PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setString(1, cliente.getDni());
            try (ResultSet filas = sentencia.executeQuery()){
                while (filas.next()){
                    trabajosCliente.add(getTrabajo(filas));
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException("No se pueden leer los trabajos del cliente: " + e.getMessage());
        }

        return trabajosCliente;
    }

    @Override
    public List<Trabajo> get(Vehiculo vehiculo) {
        // valido vehiculo no nulo
        Objects.requireNonNull(vehiculo, "El vehiculo no puede ser nulo.");
        List<Trabajo> trabajosVehiculo = new ArrayList<>();
        String sql = "SELECT cliente, vehiculo, fechaInicio, fechaFin, horas, precioMaterial, tipo FROM trabajos WHERE vehiculo = ?";

        // consigo la matricula del vehiculo y le añado el trabajo
        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setString(1, vehiculo.matricula());
            try (ResultSet filas = sentencia.executeQuery()) {
                while(filas.next()){
                    trabajosVehiculo.add(getTrabajo(filas));
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException("No se pueden leer los trabajos del vehiculo: " + e.getMessage());
        }

        return trabajosVehiculo;
    }

    @Override
    public Map<TipoTrabajo, Integer> getEstadisticasMensuales(LocalDate mes) {
        //valido no nulo
        Objects.requireNonNull(mes, "El mes no puede ser nulo.");
        Map<TipoTrabajo, Integer> estadisticas = inicializarEstadisticas();

        for(Trabajo trabajo : get()){
            LocalDate fecha = trabajo.getFechaInicio();
            if(fecha.getMonthValue() == mes.getMonthValue() && fecha.getYear() == mes.getYear()){
                TipoTrabajo tipoTrabajo= TipoTrabajo.get(trabajo);
                estadisticas.put(tipoTrabajo, estadisticas.get(tipoTrabajo) + 1);
            }
        }
        return estadisticas;
    }

    // método para crear el mapa con los tipos de trabajo al 0
    private Map<TipoTrabajo, Integer> inicializarEstadisticas(){
        Map<TipoTrabajo, Integer> estadisticas = new EnumMap<>(TipoTrabajo.class);
        for(TipoTrabajo tipoTrabajo : TipoTrabajo.values()){
            estadisticas.put(tipoTrabajo, 0);
        }
        return estadisticas;
    }

    // método validación que comprueba si el cliente y el vehiculo pueden empezar un trabajo nuevo en esa fecha
    private void comprobarTrabajo(Cliente cliente, Vehiculo vehiculo, LocalDate fechaInicio) throws TallerMecanicoExcepcion {
        for (Trabajo trabajo : get()) {
            if (!trabajo.estaCerrado()) { // si no cerrado
                // comprobar si el cliente o vehículo es el mismo que ya tiene un trabajo
                if (trabajo.getCliente().equals(cliente)) {
                    throw new TallerMecanicoExcepcion("El cliente tiene otro trabajo en curso.");
                } else if (trabajo.getVehiculo().equals(vehiculo)) {
                    throw new TallerMecanicoExcepcion("El vehículo está actualmente en el taller.");
                }
            } else {
                if (trabajo.getCliente().equals(cliente) && !fechaInicio.isAfter(trabajo.getFechaFin())) {
                    throw new TallerMecanicoExcepcion("El cliente tiene otro trabajo posterior.");
                } else if (trabajo.getVehiculo().equals(vehiculo) && !fechaInicio.isAfter(trabajo.getFechaFin())) {
                    throw new TallerMecanicoExcepcion("El vehículo tiene otro trabajo posterior.");
                }
            }
        }
    }

    @Override
    public void insertar(Trabajo trabajo) throws TallerMecanicoExcepcion {
        // validar no nulo
        Objects.requireNonNull(trabajo, "No se puede insertar un trabajo nulo.");

        // comprobar que existen el cliente y el vehiculo
        if (Clientes.getInstancia().buscar(trabajo.getCliente()) == null) {
            throw new TallerMecanicoExcepcion("No existe el cliente con ese DNI.");
        }
        if (Vehiculos.getInstancia().buscar(trabajo.getVehiculo()) == null) {
            throw new TallerMecanicoExcepcion("No existe el vehículo con esa matrícula.");
        }

        // no otro trabajo a la vez
        comprobarTrabajo(trabajo.getCliente(), trabajo.getVehiculo(), trabajo.getFechaInicio());

        String sql = "INSERT INTO trabajos (cliente, vehiculo, fechaInicio, tipo) VALUES (?, ?, ?, ?)";
        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setString(1, trabajo.getCliente().getDni());
            sentencia.setString(2, trabajo.getVehiculo().matricula());
            sentencia.setDate(3, Date.valueOf(trabajo.getFechaInicio()));
            sentencia.setString(4, TipoTrabajo.get(trabajo).toString());
            sentencia.executeUpdate();
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se puede insertar el trabajo: " + e.getMessage());
        }
    }

    // método de trabajo abierto --> vehiculo indicado
    private Trabajo getTrabajoAbierto(Vehiculo vehiculo) throws TallerMecanicoExcepcion{
        // valido no nulo
        Objects.requireNonNull(vehiculo, "No se puede trabajar sobre un vehiculo nulo.");
        Trabajo trabajoAbierto = null;
        // fecha fin nula para que trabajo abierto actual
        String sql = "SELECT cliente, vehiculo, fechaInicio, fechaFin, horas, precioMaterial, tipo FROM trabajos WHERE vehiculo = ? AND fechaFin IS NULL ";

        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setString(1, vehiculo.matricula());
            try (ResultSet filas = sentencia.executeQuery()){
                if(filas.next()){
                    trabajoAbierto = getTrabajo(filas);
                }
            }
        } catch (SQLException e){
            throw new TallerMecanicoExcepcion("No se ha podido confirmar si el trabajo del vehiculo esta abierto: " + e.getMessage());
        }

        // valido si el trabajo abierto existe
        if (trabajoAbierto == null){
            throw new TallerMecanicoExcepcion("No existe un trabajo abierto para el vehiculo con esa matricula.");
        }

        return trabajoAbierto;
    }

    @Override
    public Trabajo anadirHoras(Trabajo trabajo, int horas) throws TallerMecanicoExcepcion {
        // valido trabajo no nulo
        Objects.requireNonNull(trabajo, "No se pueden añadir horas a un trabajo nulo.");

        //buscar trabajo abierto del vehiculo
        Trabajo trabajoAbierto = getTrabajoAbierto(trabajo.getVehiculo());
        // añadimos horas
        trabajoAbierto.anadirHoras(horas);

        String sql = "UPDATE trabajos SET horas = ? WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";
        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
           sentencia.setInt(1, trabajoAbierto.getHoras());
           sentencia.setString(2, trabajoAbierto.getCliente().getDni());
           sentencia.setString(3, trabajoAbierto.getVehiculo().matricula());
           sentencia.setDate(4, Date.valueOf(trabajoAbierto.getFechaInicio()));
           sentencia.executeUpdate();
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion ("No se han podido añadir las horas: " + e.getMessage());
        }

        return trabajoAbierto;
    }

    @Override
    public Trabajo anadirPrecioMaterial(Trabajo trabajo, float precioMaterial) throws TallerMecanicoExcepcion {
        // valido trabajo no nulo
        Objects.requireNonNull(trabajo, "No se añadir precio material a un trabajo nulo.");

        //buscar trabajo abierto del vehiculo
        Trabajo trabajoAbierto = getTrabajoAbierto(trabajo.getVehiculo());

        // solo los mecanicos tienen material, valido eso
        if (trabajoAbierto instanceof Mecanico mecanico) {
            mecanico.anadirPrecioMaterial(precioMaterial);
        } else {
            throw new TallerMecanicoExcepcion("No se puede añadir precio al material para este tipo de trabajos.");
        }

        String sql = "UPDATE trabajos SET precioMaterial = ? WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";
        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setFloat(1, mecanico.getPrecioMaterial());
            sentencia.setString(2, mecanico.getCliente().getDni());
            sentencia.setString(3, mecanico.getVehiculo().matricula());
            sentencia.setDate(4, Date.valueOf(mecanico.getFechaInicio()));
            sentencia.executeUpdate();

        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido añadir un precio material al trabajo." + e.getMessage());
        }

        return mecanico;
    }

    @Override
    public Trabajo cerrar(Trabajo trabajo, LocalDate fechaFin) throws TallerMecanicoExcepcion {
        // valido no nulo
        Objects.requireNonNull(trabajo, "No se puede cerrar un trabajo nulo.");

        // buscar trabajo abierto para cerrarlo
        Trabajo trabajoAbierto = getTrabajoAbierto(trabajo.getVehiculo());
        // cierro
        trabajoAbierto.cerrar(fechaFin);

        String sql = "UPDATE trabajos SET fechaFin = ? WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";
        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setDate(1, Date.valueOf(trabajoAbierto.getFechaFin()));
            sentencia.setString(2, trabajoAbierto.getCliente().getDni());
            sentencia.setString(3, trabajoAbierto.getVehiculo().matricula());
            sentencia.setDate(4, Date.valueOf(trabajoAbierto.getFechaInicio()));
            sentencia.executeUpdate();
        } catch (SQLException e){
            throw new TallerMecanicoExcepcion("No se puede cerrar el trabajo: " + e.getMessage());
        }

        return trabajoAbierto;
    }

    @Override
    public Trabajo buscar(Trabajo trabajo) {
        // valido no nulo
        Objects.requireNonNull(trabajo, "No se puede buscar un trabajo nulo.");
        Trabajo trabajoFound = null;
        String sql = "SELECT cliente, vehiculo, fechaInicio, fechaFin, horas, precioMaterial, tipo FROM trabajos WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";

        try (PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setString(1, trabajo.getCliente().getDni());
            sentencia.setString(2, trabajo.getVehiculo().matricula());
            sentencia.setDate(3, Date.valueOf(trabajo.getFechaInicio()));
            try (ResultSet filas = sentencia.executeQuery()) {
                if (filas.next()){
                    trabajoFound = getTrabajo(filas);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException("No se puede buscar el trabajo: " + e.getMessage());
        }
        return trabajoFound;
    }

    @Override
    public void borrar(Trabajo trabajo) throws TallerMecanicoExcepcion {
        // valido no nulo
        Objects.requireNonNull(trabajo, "No se puede borrar un trabajo nulo.");

        // comprobar que existe antes de borrar
        if(buscar(trabajo) == null){
            throw new TallerMecanicoExcepcion("No existe el trabajo con ese cliente, vehiculo y fecha de inicio.");
        }

        String sql = "DELETE FROM trabajos WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";
        try(PreparedStatement sentencia = conexion.prepareStatement(sql)){
            sentencia.setString(1, trabajo.getCliente().getDni());
            sentencia.setString(2, trabajo.getVehiculo().matricula());
            sentencia.setDate(3, Date.valueOf(trabajo.getFechaInicio()));
            sentencia.executeUpdate();
        } catch (SQLException e){
            throw new TallerMecanicoExcepcion("No se puede borrar ese trabajo: " + e.getMessage());
        }
    }
}
