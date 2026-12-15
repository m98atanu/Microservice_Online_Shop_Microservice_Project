package com.microservices.demo.service;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.microservices.demo.DTO.UpdatedCustomerDetails;
import com.microservices.demo.exceptionhandler.EmailIdNotUniqueException;
import com.microservices.demo.exceptionhandler.InvalidCustomerIdException;
import com.microservices.demo.model.CustomerEntity;
import com.microservices.demo.repository.CustomerAddressRepository;
import com.microservices.demo.repository.CustomerRepository;

@Service
public class CustomerService {
	private static final Logger log = LoggerFactory.getLogger(CustomerService.class);
	
	@Autowired CustomerRepository customerRepo;
	@Autowired CustomerAddressRepository customerAddressRepo;
	@Autowired com.microservices.demo.repository.CustomerAddressHistoryRepository addressHistoryRepo;

	public java.util.List<com.microservices.demo.model.CustomerAddressHistory> getAddressHistory(int customerId) {
		return addressHistoryRepo.findByCustomerIdOrderByArchivedAtDesc(customerId);
	}
	
	public int addCustomer (CustomerEntity customer) throws EmailIdNotUniqueException{
		customer.setCustomerEmail(customer.getCustomerEmail().trim().toLowerCase(java.util.Locale.ROOT));
		Optional<CustomerEntity> customerInDbWithSameEmail = 
				customerRepo.findByCustomerEmail(customer.getCustomerEmail());
		if(customerInDbWithSameEmail.isEmpty()) {
			int customerId = customerRepo.save(customer).getCustomerId();
			log.info("Customer profile created customerId={} email={}", customerId, customer.getCustomerEmail());
			return customerId;
		}
		else {
			log.warn("Customer registration rejected because email already exists email={}", customer.getCustomerEmail());
			throw new EmailIdNotUniqueException("The email address has been used; provide a unique email address to proceed");
		}
	}
	
	public CustomerEntity searchCustomer(int customerId) throws InvalidCustomerIdException {
		Optional<CustomerEntity> customer = customerRepo.findById(customerId);
		if(customer.isPresent()) {
			return customer.get();
		}
		else throw new InvalidCustomerIdException("Invalid Customer Id");
	}

	public CustomerEntity searchCustomerByEmail(String email) throws InvalidCustomerIdException {
		return customerRepo.findByCustomerEmail(email)
				.orElseThrow(() -> new InvalidCustomerIdException("No customer account matches the authenticated email"));
	}

	@org.springframework.transaction.annotation.Transactional
	public void updateEmail(String currentEmail, String newEmail) {
		String oldAddress = currentEmail.trim().toLowerCase(java.util.Locale.ROOT);
		String newAddress = newEmail.trim().toLowerCase(java.util.Locale.ROOT);
		CustomerEntity customer = customerRepo.findByCustomerEmail(oldAddress)
				.orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
						org.springframework.http.HttpStatus.NOT_FOUND, "Customer profile was not found"));
		CustomerEntity existing = customerRepo.findByCustomerEmail(newAddress).orElse(null);
		if (existing != null && existing.getCustomerId() != customer.getCustomerId())
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.CONFLICT, "Email address is already in use");
		customer.setCustomerEmail(newAddress);
		customerRepo.save(customer);
		log.info("Customer profile email updated customerId={} email={}", customer.getCustomerId(), newAddress);
	}
	
	@org.springframework.transaction.annotation.Transactional
	public String updateCustomer(int customerId, UpdatedCustomerDetails updatedDetails) throws InvalidCustomerIdException{
		Optional<CustomerEntity>customerInDb = customerRepo.findById(customerId);
		customerInDb.ifPresentOrElse(
				customer->{
					CustomerEntity customerToUpdate = customerInDb.get();
					updatedDetails.getCustomerEmail().ifPresent(email-> customerToUpdate.setCustomerEmail(email));
					updatedDetails.getCustomerShippingAddress().ifPresent(adrs -> updateAddress(customerToUpdate, adrs));
				},
				()-> {
					throw new RuntimeException(new InvalidCustomerIdException("Invalid customerId"));
				});
		return "hi "+customerInDb.get().getCustomerName()+"!!! Your data has beeen upaded successfully :)";
	}

	private void updateAddress(CustomerEntity customer, com.microservices.demo.model.CustomerAddress requested) {
		com.microservices.demo.model.CustomerAddress current = customer.getCustomerShippingAddress();
		if (sameAddress(current, requested)) return;

		archiveAddress(customer, requested);
		if (current == null) {
			current = new com.microservices.demo.model.CustomerAddress();
			customer.setCustomerShippingAddress(current);
		}
		current.setDoorNo(requested.getDoorNo());
		current.setStreetName(requested.getStreetName());
		current.setLayout(requested.getLayout());
		current.setCity(requested.getCity());
		current.setPincode(requested.getPincode());
	}

	private void archiveAddress(CustomerEntity customer, com.microservices.demo.model.CustomerAddress address) {
		if (address == null) return;
		com.microservices.demo.model.CustomerAddress current = customer.getCustomerShippingAddress();
		if (sameAddress(current, address)) return;
		if (current == null || (current.getStreetName() == null && current.getCity() == null)) return;
		var history = new com.microservices.demo.model.CustomerAddressHistory();
		history.setCustomerId(customer.getCustomerId()); history.setAddressType("SHIPPING");
		history.setDoorNo(current.getDoorNo()); history.setStreetName(current.getStreetName());
		history.setLayout(current.getLayout()); history.setCity(current.getCity()); history.setPincode(current.getPincode());
		history.setArchivedAt(java.time.Instant.now()); addressHistoryRepo.save(history);
	}

	private boolean sameAddress(com.microservices.demo.model.CustomerAddress left,
			com.microservices.demo.model.CustomerAddress right) {
		return left != null && right != null && left.getDoorNo() == right.getDoorNo()
				&& left.getPincode() == right.getPincode()
				&& java.util.Objects.equals(left.getStreetName(), right.getStreetName())
				&& java.util.Objects.equals(left.getLayout(), right.getLayout())
				&& java.util.Objects.equals(left.getCity(), right.getCity());
	}
	
	public String deleteCustomer(int customerId)throws InvalidCustomerIdException{
		Optional<CustomerEntity> customerInDb = customerRepo.findById(customerId);
		customerInDb.ifPresentOrElse(
				(customer)-> customerRepo.deleteById(customerId),
				()-> {
					throw new RuntimeException(new InvalidCustomerIdException("Invalid customerId"));
				}
				);
		return "Hi "+ customerInDb.get().getCustomerName()+" Your data has been deleted succussfully, "
				+ "you are no longer a customer of this ShoppingKart :(";
	}
}


















