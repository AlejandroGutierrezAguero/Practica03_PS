package es.unican.ps.hoteles.web;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import es.unican.ps.hoteles.common.businessLayer.IBusquedaHotelesRemota;
import es.unican.ps.hoteles.common.businessLayer.IReservasPersonalRemota;
import es.unican.ps.hoteles.common.entities.Cliente;
import es.unican.ps.hoteles.common.entities.Hotel;
import es.unican.ps.hoteles.common.entities.Pago;
import es.unican.ps.hoteles.common.entities.Reserva;
import es.unican.ps.hoteles.common.entities.SolicitudHabitacion;
import es.unican.ps.hoteles.common.entities.TipoTarjeta;
import es.unican.ps.hoteles.common.exceptions.DataAccessException;
import es.unican.ps.hoteles.common.exceptions.FechasInvalidasException;
import es.unican.ps.hoteles.common.exceptions.ParametrosInvalidosException;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.SessionScoped;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Named;

@Named
@SessionScoped
public class ReservasBean implements Serializable {

    @EJB
    private IBusquedaHotelesRemota busquedaHoteles;
    @EJB
    private IReservasPersonalRemota reservasPersonal;

    private String nombreHotel;
    private String localidad;
    private List<Hotel> hoteles;
    private LocalDate fechaEntrada;
    private LocalDate fechaSalida;
    private List<SolicitudHabitacion> habitacionesDisponibles;
    private Hotel hotel;
    private Map<Integer, Integer> cantidadesSolicitadas;
    private List<SolicitudHabitacion> solicitudes;
    private double precioTotal;

    private String nombreCliente;
    private String primerApellido;
    private String segundoApellido;
    private String dni;
    private String email;
    private TipoTarjeta tipoTarjeta;
    private String numeroTarjeta;
    private String cvc;
    private Integer mesCaducidad;
    private Integer anhoCaducidad;
    private Reserva reserva;

    public String doBuscarHotel() {
        boolean tieneNombre = (nombreHotel != null && !nombreHotel.trim().isEmpty());
        boolean tieneLocalidad = (localidad != null && !localidad.trim().isEmpty());

        if (tieneNombre == tieneLocalidad) {
            musetraError("Debes rellenar únicamente el nombre del hotel o la localidad.");
            return null;
        }

        hoteles = new ArrayList<>();

        try{
            if (tieneNombre) {
                Hotel h = busquedaHoteles.buscarHotelPorNombre(nombreHotel.trim());
                if (h == null) {
                    musetraError("Hotel no encontrado.");
                    return null;
                }
                hoteles.add(h);

            } else {
                hoteles = busquedaHoteles.buscarHotelPorLocalidad(localidad.trim());
                if (hoteles.isEmpty()) {
                    musetraError("No existen hoteles para esa localidad.");
                    return null;
                }
            }
        } catch (DataAccessException e) {
            musetraError("Error en acceso a datos.");
            return null;
        }

        return "listaHoteles.xhtml";
    }

    public String doVerDisponibilidad(Hotel hotel) {
        this.hotel = hotel;
        try {
            habitacionesDisponibles = reservasPersonal.consultarHabitacionesHotel(hotel.getIdHotel(), fechaEntrada, fechaSalida);
            if (habitacionesDisponibles.isEmpty()) {
                musetraError("No hay disponibilidad, pruebe otras fechas.");
                return null;
            }

            cantidadesSolicitadas = new HashMap<>();
            for (SolicitudHabitacion sh : habitacionesDisponibles) {
                cantidadesSolicitadas.put(sh.getHabitacion().getIdHabitacion(), 0);
            }

        } catch (DataAccessException e) {
            musetraError("Error en acceso a datos.");
            return null;
        } catch (FechasInvalidasException e) {
            musetraError("Debes introducir unas fechas válidas.");
            return null;
        }

        return "disponibilidadHotel.xhtml";
    }

    public String doReservar() {
        solicitudes = new ArrayList<>();
        String tipoNoDisponible = null;

        try {
            for (SolicitudHabitacion sh : habitacionesDisponibles) {
                int idHabitacion = sh.getHabitacion().getIdHabitacion();
                Integer pedidas = cantidadesSolicitadas.get(idHabitacion);

                if (pedidas != null) {
                    if (pedidas < 0) {
                        musetraError("Cantidad de habitaciones no válida.");
                        return null;
                    } else if (pedidas > 0) {
                        if (pedidas > sh.getCantidad() && tipoNoDisponible == null) {
                            tipoNoDisponible = sh.getHabitacion().getTipo().toString();
                        }
                        solicitudes.add(new SolicitudHabitacion(sh.getHabitacion(), pedidas));
                    }
                }
            }

            if (solicitudes.isEmpty()) {
                musetraError("Debes seleccionar al menos una habitación.");
                return null;
            }

            precioTotal = reservasPersonal.solictarHabitaciones(hotel.getIdHotel(), fechaEntrada, fechaSalida, solicitudes);
            if (precioTotal == -1) {
                musetraError("Habitación de tipo " + tipoNoDisponible + " no disponible.");
                return null;
            }

        } catch (ParametrosInvalidosException e) {
            musetraError("Cantidad de habitaciones no válida.");
            return null;
        } catch (FechasInvalidasException e) {
            musetraError("Debes introducir unas fechas válidas.");
            return null;
        } catch (DataAccessException e) {
            musetraError("Error en acceso a datos.");
            return null;
        }

        return "confirmarReserva.xhtml";
    }

    public String doConfirmarReserva() {
        try {
            String segAp = null;
            if (segundoApellido != null && !segundoApellido.trim().isEmpty()) {
                segAp = segundoApellido.trim();
            }

            Cliente cliente = new Cliente(dni.trim(), nombreCliente.trim(), primerApellido.trim(), segAp, email.trim());
            Pago pago = new Pago(numeroTarjeta.trim(), cvc.trim(), mesCaducidad, anhoCaducidad, tipoTarjeta);

            reserva = reservasPersonal.reservar(hotel.getIdHotel(), fechaEntrada, fechaSalida, solicitudes, cliente, pago);

            if (reserva == null) {
                musetraError("No se ha podido completar la reserva. Comprueba la disponibilidad.");
                return null;
            }

        } catch (ParametrosInvalidosException e) {
            musetraError("Los datos del cliente o de la tarjeta no son válidos.");
            return null;
        } catch (FechasInvalidasException e) {
            musetraError("Debes introducir unas fechas válidas.");
            return null;
        } catch (DataAccessException e) {
            musetraError("Error en acceso a datos.");
            return null;
        }

        return "reservaConfirmada.xhtml";
    }

    public String doCerrar() {
        nombreHotel = null;
        localidad = null;
        hoteles = null;
        hotel = null;
        fechaEntrada = null;
        fechaSalida = null;
        habitacionesDisponibles = null;
        cantidadesSolicitadas = null;
        solicitudes = null;
        precioTotal = 0;
        nombreCliente = null;
        primerApellido = null;
        segundoApellido = null;
        dni = null;
        email = null;
        tipoTarjeta = null;
        numeroTarjeta = null;
        cvc = null;
        mesCaducidad = null;
        anhoCaducidad = null;
        reserva = null;

        return "index.xhtml?faces-redirect=true";
    }

    public TipoTarjeta[] getTiposTarjeta() {
        return TipoTarjeta.values();
    }

    private void musetraError (String mensaje) {
        FacesContext.getCurrentInstance().addMessage(null,
            new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", mensaje));
    }

    public ReservasBean() {}

    public String getNombreHotel() {
        return nombreHotel;
    }

    public void setNombreHotel(String nombreHotel) {
        this.nombreHotel = nombreHotel;
    }

    public String getLocalidad() {
        return localidad;
    }

    public void setLocalidad(String localidad) {
        this.localidad = localidad;
    }
    
    public List<Hotel> getHoteles() {
        return hoteles;
    }

    public void setHoteles(List<Hotel> hoteles) {
        this.hoteles = hoteles;
    }

    public LocalDate getFechaEntrada() {
        return fechaEntrada;
    }

    public void setFechaEntrada(LocalDate fechaEntrada) {
        this.fechaEntrada = fechaEntrada;
    }

    public LocalDate getFechaSalida() {
        return fechaSalida;
    }

    public void setFechaSalida(LocalDate fechaSalida) {
        this.fechaSalida = fechaSalida;
    }

    public List<SolicitudHabitacion> getHabitacionesDisponibles() {
        return habitacionesDisponibles;
    }

    public void setHabitacionesDisponibles(List<SolicitudHabitacion> habitacionesDisponibles) {
        this.habitacionesDisponibles = habitacionesDisponibles;
    }

    public Hotel getHotel() {
        return hotel;
    }

    public void setHotel(Hotel hotel) {
        this.hotel = hotel;
    }

    public Map<Integer, Integer> getCantidadesSolicitadas() {
        return cantidadesSolicitadas;
    }

    public void setCantidadesSolicitadas(Map<Integer, Integer> cantidadesSolicitadas) {
        this.cantidadesSolicitadas = cantidadesSolicitadas;
    }

    public List<SolicitudHabitacion> getSolicitudes() {
        return solicitudes;
    }

    public void setSolicitudes(List<SolicitudHabitacion> solicitudes) {
        this.solicitudes = solicitudes;
    }

    public double getPrecioTotal() {
        return precioTotal;
    }

    public void setPrecioTotal(double precioTotal) {
        this.precioTotal = precioTotal;
    }

    public String getNombreCliente() {
        return nombreCliente;
    }

    public void setNombreCliente(String nombreCliente) {
        this.nombreCliente = nombreCliente;
    }

    public String getPrimerApellido() {
        return primerApellido;
    }

    public void setPrimerApellido(String primerApellido) {
        this.primerApellido = primerApellido;
    }

    public String getSegundoApellido() {
        return segundoApellido;
    }

    public void setSegundoApellido(String segundoApellido) {
        this.segundoApellido = segundoApellido;
    }

    public String getDni() {
        return dni;
    }

    public void setDni(String dni) {
        this.dni = dni;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public TipoTarjeta getTipoTarjeta() {
        return tipoTarjeta;
    }

    public void setTipoTarjeta(TipoTarjeta tipoTarjeta) {
        this.tipoTarjeta = tipoTarjeta;
    }

    public String getNumeroTarjeta() {
        return numeroTarjeta;
    }

    public void setNumeroTarjeta(String numeroTarjeta) {
        this.numeroTarjeta = numeroTarjeta;
    }

    public String getCvc() {
        return cvc;
    }

    public void setCvc(String cvc) {
        this.cvc = cvc;
    }

    public Integer getMesCaducidad() {
        return mesCaducidad;
    }

    public void setMesCaducidad(Integer mesCaducidad) {
        this.mesCaducidad = mesCaducidad;
    }

    public Integer getAnhoCaducidad() {
        return anhoCaducidad;
    }

    public void setAnhoCaducidad(Integer anhoCaducidad) {
        this.anhoCaducidad = anhoCaducidad;
    }

    public Reserva getReserva() {
        return reserva;
    }

    public void setReserva(Reserva reserva) {
        this.reserva = reserva;
    }

}