package com.agenticqa.apis.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A customer as sent to and returned by the service (Jackson); null fields are left out of requests and unknown
 * response fields are ignored.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class Customer {

    private Long id;
    private String name;
    private String email;
    private String status;

    /** For Jackson. */
    public Customer() {}

    /** A customer to create; the service sets id and status. */
    public Customer(String name, String email) {
        this.name = name;
        this.email = email;
    }

    /** A customer with every field, for example one read from the customers page. */
    public Customer(Long id, String name, String email, String status) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "Customer[id=" + id + ", name=" + name + ", email=" + email + ", status=" + status + "]";
    }
}
